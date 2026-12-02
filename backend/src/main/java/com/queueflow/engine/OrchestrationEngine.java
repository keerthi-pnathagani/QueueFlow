package com.queueflow.engine;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.*;
import com.queueflow.mail.EmailNotifier;
import com.queueflow.realtime.RealtimeEvents;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.JourneyRepository;
import com.queueflow.repository.JourneyStageRepository;
import com.queueflow.service.AuditService;
import com.queueflow.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * The journey orchestration engine: instantiates workflows, resolves stage dependencies, activates stages
 * (token + counter allocation) and completes journeys.
 */
@Service
public class OrchestrationEngine {

    private static final Logger log = LoggerFactory.getLogger(OrchestrationEngine.class);
    private static final int MAX_ACTIVE_JOURNEYS_PER_CUSTOMER = 3;
    private static final String REF_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JourneyRepository journeys;
    private final JourneyStageRepository stages;
    private final DepartmentRepository departments;
    private final TokenNumberService tokens;
    private final AllocationService allocation;
    private final NotificationService notifications;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final EmailNotifier mail;

    public OrchestrationEngine(JourneyRepository journeys, JourneyStageRepository stages,
                               DepartmentRepository departments, TokenNumberService tokens,
                               AllocationService allocation, NotificationService notifications, AuditService audit,
                               ApplicationEventPublisher events, EmailNotifier mail) {
        this.mail = mail;
        this.journeys = journeys;
        this.stages = stages;
        this.departments = departments;
        this.tokens = tokens;
        this.allocation = allocation;
        this.notifications = notifications;
        this.audit = audit;
        this.events = events;
    }

    /** Creates a journey from a workflow template and activates every stage without prerequisites. */
    @Transactional
    public Journey startJourney(Workflow workflow, User customer, Priority priority, JourneyChannel channel,
                                String notes, User createdBy) {
        if (!workflow.isActive()) {
            throw Errors.conflict("WORKFLOW_INACTIVE", "This service is currently not available");
        }
        if (workflow.getSteps().isEmpty()) {
            throw Errors.conflict("WORKFLOW_EMPTY", "This service has no steps configured");
        }
        List<Journey> active = journeys.findByCustomerIdAndStatusOrderByCreatedAtDesc(customer.getId(), JourneyStatus.ACTIVE);
        if (active.stream().anyMatch(j -> j.getWorkflow() != null && j.getWorkflow().getId().equals(workflow.getId()))) {
            throw Errors.conflict("DUPLICATE_JOURNEY", "There is already an active '" + workflow.getName()
                    + "' request for this customer");
        }
        if (active.size() >= MAX_ACTIVE_JOURNEYS_PER_CUSTOMER) {
            throw Errors.conflict("TOO_MANY_JOURNEYS",
                    "A customer can have at most " + MAX_ACTIVE_JOURNEYS_PER_CUSTOMER + " active requests");
        }
        for (WorkflowStep step : workflow.getSteps()) {
            if (!step.getService().isActive() || !step.getService().getDepartment().isActive()) {
                throw Errors.conflict("SERVICE_UNAVAILABLE",
                        "Service '" + step.getService().getName() + "' is currently unavailable");
            }
        }

        Journey j = new Journey();
        j.setReferenceNo(newReference());
        j.setCustomer(customer);
        j.setWorkflow(workflow);
        j.setWorkflowName(workflow.getName());
        j.setPriority(priority == null ? Priority.NORMAL : priority);
        j.setChannel(channel);
        j.setNotes(notes);
        j.setCreatedBy(createdBy);

        // Copy the template DAG into journey-specific stages.
        Map<Long, JourneyStage> byStep = new HashMap<>();
        for (WorkflowStep step : workflow.getSteps()) {
            JourneyStage s = new JourneyStage();
            s.setJourney(j);
            s.setService(step.getService());
            s.setDepartment(step.getService().getDepartment());
            s.setStepOrder(step.getStepOrder());
            s.setPriorityRank(j.getPriority().rank());
            j.getStages().add(s);
            byStep.put(step.getId(), s);
        }
        for (WorkflowStep step : workflow.getSteps()) {
            step.getPrerequisites().forEach(p -> byStep.get(step.getId()).getPrerequisites().add(byStep.get(p.getId())));
        }
        journeys.saveAndFlush(j);

        audit.record("JOURNEY_STARTED", "JOURNEY", j.getId(),
                j.getReferenceNo() + " " + workflow.getCode() + " for " + customer.getFullName() + " via " + channel);
        notifications.notify(customer.getId(), NotificationType.INFO, "Request registered",
                "Your request " + j.getReferenceNo() + " (" + j.getWorkflowName() + ") has been registered.", j.getId());
        activateReadyStages(j);
        mail.journeyRegistered(j);
        return j;
    }

    /** Activates every LOCKED stage whose prerequisites are all completed or skipped. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void activateReadyStages(Journey j) {
        if (j.getStatus() != JourneyStatus.ACTIVE) {
            return;
        }
        List<JourneyStage> ready = j.getStages().stream()
                .filter(s -> s.getStatus() == StageStatus.LOCKED)
                .filter(s -> s.getPrerequisites().stream().allMatch(p -> p.getStatus().isSatisfied()))
                // consistent lock order across departments avoids deadlocks between concurrent activations
                .sorted(Comparator.comparing((JourneyStage s) -> s.getDepartment().getId()).thenComparing(JourneyStage::getStepOrder))
                .toList();
        for (JourneyStage s : ready) {
            activate(s);
        }
    }

    private void activate(JourneyStage s) {
        Department dept = departments.lockById(s.getDepartment().getId())
                .orElseThrow(() -> Errors.notFound("Department", s.getDepartment().getId()));
        s.setTokenNumber(tokens.nextToken(dept));
        s.setStatus(StageStatus.WAITING);
        s.setQueuedAt(LocalDateTime.now());
        s.setPriorityRank(s.getJourney().getPriority().rank());
        allocation.assign(s);
        stages.save(s);
        log.debug("Activated stage {} token {} in {}", s.getId(), s.getTokenNumber(), dept.getCode());

        String where = dept.getName() + (dept.getLocation() != null ? " (" + dept.getLocation() + ")" : "");
        String counter = s.getCounter() != null ? " Expected counter: " + s.getCounter().getName() + "." : "";
        notifications.notify(s.getJourney().getCustomer().getId(), NotificationType.STAGE_ACTIVATED,
                "Next: " + s.getService().getName(),
                "Your token is " + s.getTokenNumber() + ". Please proceed to " + where + " and wait to be called." + counter,
                s.getJourney().getId());
        publishQueueChange(s.getJourney().getId(), dept.getId());
    }

    /** Called after a stage becomes COMPLETED or SKIPPED: unlocks dependants and completes the journey if done. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void onStageSatisfied(JourneyStage stage) {
        Journey j = stage.getJourney();
        activateReadyStages(j);
        completeIfDone(j);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void completeIfDone(Journey j) {
        if (j.getStatus() == JourneyStatus.ACTIVE && j.getStages().stream().allMatch(s -> s.getStatus().isSatisfied())) {
            j.setStatus(JourneyStatus.COMPLETED);
            j.setCompletedAt(LocalDateTime.now());
            audit.record("JOURNEY_COMPLETED", "JOURNEY", j.getId(), j.getReferenceNo());
            notifications.notify(j.getCustomer().getId(), NotificationType.JOURNEY_COMPLETED, "All done!",
                    "Your request " + j.getReferenceNo() + " (" + j.getWorkflowName() + ") is complete. Thank you for your visit.",
                    j.getId());
            mail.journeyCompleted(j);
        }
    }

    /** Cancels (or expires) a journey: all unfinished stages leave their queues. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void terminate(Journey j, JourneyStatus finalStatus, String reason) {
        if (j.getStatus() != JourneyStatus.ACTIVE) {
            throw Errors.conflict("JOURNEY_NOT_ACTIVE", "Journey is already " + j.getStatus());
        }
        Set<Long> depts = new HashSet<>();
        for (JourneyStage s : j.getStages()) {
            if (!s.getStatus().isTerminal()) {
                if (s.getStatus() != StageStatus.LOCKED) {
                    depts.add(s.getDepartment().getId());
                }
                s.setStatus(StageStatus.CANCELLED);
                s.setStatusReason(reason);
            }
        }
        j.setStatus(finalStatus);
        j.setCancelledAt(LocalDateTime.now());
        j.setCancelReason(reason);
        audit.record("JOURNEY_" + finalStatus, "JOURNEY", j.getId(), j.getReferenceNo() + ": " + reason);
        if (finalStatus == JourneyStatus.CANCELLED) {
            notifications.notify(j.getCustomer().getId(), NotificationType.JOURNEY_CANCELLED, "Request cancelled",
                    "Your request " + j.getReferenceNo() + " was cancelled" + (reason != null ? ": " + reason : "."), j.getId());
        }
        mail.journeyClosed(j, finalStatus, reason);
        if (!depts.isEmpty()) {
            events.publishEvent(new RealtimeEvents.QueueChanged(depts, j.getId()));
        }
    }

    public void publishQueueChange(Long journeyId, Long... departmentIds) {
        events.publishEvent(new RealtimeEvents.QueueChanged(new HashSet<>(Arrays.asList(departmentIds)), journeyId));
    }

    private String newReference() {
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("QF-").append(date).append('-');
            for (int i = 0; i < 4; i++) {
                sb.append(REF_ALPHABET.charAt(RANDOM.nextInt(REF_ALPHABET.length())));
            }
            String ref = sb.toString();
            if (journeys.findByReferenceNoIgnoreCase(ref).isEmpty()) {
                return ref;
            }
        }
        throw new IllegalStateException("Could not generate a unique journey reference");
    }
}
