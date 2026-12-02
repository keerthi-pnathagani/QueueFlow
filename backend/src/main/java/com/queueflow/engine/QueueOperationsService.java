package com.queueflow.engine;

import com.queueflow.common.exception.Errors;
import com.queueflow.config.AppProperties;
import com.queueflow.domain.*;
import com.queueflow.dto.JourneyDtos.JourneyResponse;
import com.queueflow.dto.JourneyDtos.ReferralRequest;
import com.queueflow.dto.JourneyDtos.StageResponse;
import com.queueflow.dto.MasterDataDtos.CounterResponse;
import com.queueflow.dto.QueueDtos.CounterConsole;
import com.queueflow.dto.QueueDtos.CounterStats;
import com.queueflow.dto.QueueDtos.QueueTicket;
import com.queueflow.mail.EmailNotifier;
import com.queueflow.repository.*;
import com.queueflow.security.CurrentUser;
import com.queueflow.service.AuditService;
import com.queueflow.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import com.queueflow.service.CounterAdminService;

/**
 * Staff-facing queue operations: counter lifecycle (open/pause/resume/close), calling customers and the
 * stage lifecycle (recall, start, complete, skip, no-show, requeue, transfer, referral).
 */
@Service
@Transactional
public class QueueOperationsService {

    private static final Set<CounterStatus> OPERATING = EnumSet.of(CounterStatus.OPEN, CounterStatus.PAUSED);

    private final ServiceCounterRepository counters;
    private final JourneyStageRepository stages;
    private final JourneyRepository journeys;
    private final DepartmentRepository departments;
    private final UserRepository users;
    private final ServiceOfferingRepository services;
    private final AllocationService allocation;
    private final OrchestrationEngine engine;
    private final QueueSnapshotFactory snapshots;
    private final JourneyViewService views;
    private final EtaService eta;
    private final NotificationService notifications;
    private final AuditService audit;
    private final boolean workStealing;
    private final EmailNotifier mail;

    public QueueOperationsService(ServiceCounterRepository counters, JourneyStageRepository stages,
                                  JourneyRepository journeys, DepartmentRepository departments, UserRepository users,
                                  ServiceOfferingRepository services, AllocationService allocation,
                                  OrchestrationEngine engine, QueueSnapshotFactory snapshots, JourneyViewService views,
                                  EtaService eta, NotificationService notifications, AuditService audit,
                                  AppProperties props, EmailNotifier mail) {
        this.mail = mail;
        this.counters = counters;
        this.stages = stages;
        this.journeys = journeys;
        this.departments = departments;
        this.users = users;
        this.services = services;
        this.allocation = allocation;
        this.engine = engine;
        this.snapshots = snapshots;
        this.views = views;
        this.eta = eta;
        this.notifications = notifications;
        this.audit = audit;
        this.workStealing = props.engine().workStealing();
    }

    // ================================================================ counter lifecycle

    public CounterConsole openCounter(Long counterId) {
        CurrentUser me = CurrentUser.get();
        ServiceCounter c = loadCounter(counterId);
        requireDepartmentAccess(me, c.getDepartment().getId());
        lockDepartment(c.getDepartment().getId());
        if (!c.isActive() || !c.getDepartment().isActive()) {
            throw Errors.conflict("COUNTER_INACTIVE", "This counter is not in service");
        }
        if (c.getStatus() != CounterStatus.CLOSED && c.getOperator() != null && !c.getOperator().getId().equals(me.id())) {
            throw Errors.conflict("COUNTER_TAKEN", "Counter is already operated by " + c.getOperator().getFullName());
        }
        counters.findByOperatorIdAndStatusIn(me.id(), OPERATING).stream()
                .filter(other -> !other.getId().equals(c.getId()))
                .findFirst()
                .ifPresent(other -> {
                    throw Errors.conflict("ALREADY_OPERATING",
                            "You are already operating " + other.getName() + " (" + other.getDepartment().getName()
                                    + "). Close it first.");
                });
        c.setOperator(users.getReferenceById(me.id()));
        c.setStatus(CounterStatus.OPEN);
        allocation.rebalance(c.getDepartment().getId());
        audit.record("COUNTER_OPENED", "COUNTER", c.getId(), c.getDepartment().getCode() + "/" + c.getCode());
        engine.publishQueueChange(null, c.getDepartment().getId());
        return console(counterId);
    }

    public CounterConsole pauseCounter(Long counterId) {
        ServiceCounter c = operatedCounter(counterId, CounterStatus.OPEN);
        lockDepartment(c.getDepartment().getId());
        requireIdle(c);
        c.setStatus(CounterStatus.PAUSED);
        allocation.rebalance(c.getDepartment().getId());
        audit.record("COUNTER_PAUSED", "COUNTER", c.getId(), c.getCode());
        engine.publishQueueChange(null, c.getDepartment().getId());
        return console(counterId);
    }

    public CounterConsole resumeCounter(Long counterId) {
        ServiceCounter c = operatedCounter(counterId, CounterStatus.PAUSED);
        lockDepartment(c.getDepartment().getId());
        c.setStatus(CounterStatus.OPEN);
        allocation.rebalance(c.getDepartment().getId());
        audit.record("COUNTER_RESUMED", "COUNTER", c.getId(), c.getCode());
        engine.publishQueueChange(null, c.getDepartment().getId());
        return console(counterId);
    }

    public CounterConsole closeCounter(Long counterId) {
        CurrentUser me = CurrentUser.get();
        ServiceCounter c = loadCounter(counterId);
        requireOperator(me, c);
        if (c.getStatus() == CounterStatus.CLOSED) {
            throw Errors.conflict("COUNTER_CLOSED", "Counter is already closed");
        }
        lockDepartment(c.getDepartment().getId());
        requireIdle(c);
        c.setStatus(CounterStatus.CLOSED);
        c.setOperator(null);
        allocation.rebalance(c.getDepartment().getId());
        audit.record("COUNTER_CLOSED", "COUNTER", c.getId(), c.getCode());
        engine.publishQueueChange(null, c.getDepartment().getId());
        return console(counterId);
    }

    // ================================================================ calling

    /**
     * Calls the next customer: highest priority first, then longest wait. The counter's own lane and the
     * unassigned pool are preferred; with work-stealing enabled an idle counter also takes tickets queued for
     * busier counters. Customers currently at another counter are skipped but keep their place.
     */
    public CounterConsole callNext(Long counterId) {
        ServiceCounter c = operatedCounter(counterId, CounterStatus.OPEN);
        lockDepartment(c.getDepartment().getId());
        requireIdle(c);
        Set<Long> busy = stages.findBusyCustomerIds();
        List<JourneyStage> eligible = stages.findWaitingByDepartment(c.getDepartment().getId()).stream()
                .filter(s -> c.canServe(s.getService()))
                .filter(s -> !busy.contains(s.getJourney().getCustomer().getId()))
                .toList();
        Optional<JourneyStage> next = eligible.stream()
                .filter(s -> s.getCounter() == null || s.getCounter().getId().equals(c.getId()))
                .findFirst();
        if (next.isEmpty() && workStealing) {
            next = eligible.stream().findFirst();
        }
        JourneyStage stage = next.orElseThrow(() -> Errors.conflict("QUEUE_EMPTY",
                "No customers are waiting for this counter right now"));
        call(c, stage);
        return console(counterId);
    }

    /** Calls a specific waiting ticket (e.g. a customer who explains they have an appointment). */
    public CounterConsole callSpecific(Long counterId, Long stageId) {
        ServiceCounter c = operatedCounter(counterId, CounterStatus.OPEN);
        lockDepartment(c.getDepartment().getId());
        requireIdle(c);
        JourneyStage s = loadStage(stageId);
        if (s.getStatus() != StageStatus.WAITING || !s.getDepartment().getId().equals(c.getDepartment().getId())) {
            throw Errors.conflict("NOT_WAITING", "This ticket is not waiting in this department");
        }
        if (!c.canServe(s.getService())) {
            throw Errors.conflict("SERVICE_NOT_SUPPORTED", "This counter does not provide " + s.getService().getName());
        }
        if (stages.findBusyCustomerIds().contains(s.getJourney().getCustomer().getId())) {
            throw Errors.conflict("CUSTOMER_BUSY", "This customer is currently being served at another counter");
        }
        call(c, s);
        return console(counterId);
    }

    private void call(ServiceCounter c, JourneyStage s) {
        s.setStatus(StageStatus.CALLED);
        s.setCounter(c);
        s.setCalledAt(LocalDateTime.now());
        s.setServedBy(users.getReferenceById(CurrentUser.get().id()));
        audit.record("TICKET_CALLED", "STAGE", s.getId(), s.getTokenNumber() + " -> " + c.getName());
        Department d = c.getDepartment();
        notifications.notify(s.getJourney().getCustomer().getId(), NotificationType.CALLED,
                "It's your turn: " + s.getTokenNumber(),
                "Please proceed to " + c.getName() + " — " + d.getName()
                        + (d.getLocation() != null ? ", " + d.getLocation() : "") + ".",
                s.getJourney().getId());
        mail.called(s);
        engine.publishQueueChange(s.getJourney().getId(), d.getId());
    }

    // ================================================================ stage lifecycle

    public CounterConsole recall(Long stageId) {
        JourneyStage s = stageAtMyCounter(stageId, EnumSet.of(StageStatus.CALLED));
        s.setRecallCount(s.getRecallCount() + 1);
        audit.record("TICKET_RECALLED", "STAGE", s.getId(), s.getTokenNumber() + " recall #" + s.getRecallCount());
        notifications.notify(s.getJourney().getCustomer().getId(), NotificationType.RECALLED,
                "Reminder: " + s.getTokenNumber() + " is being called",
                "Please proceed to " + s.getCounter().getName() + " — " + s.getDepartment().getName() + " now.",
                s.getJourney().getId());
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return console(s.getCounter().getId());
    }

    public CounterConsole start(Long stageId) {
        JourneyStage s = stageAtMyCounter(stageId, EnumSet.of(StageStatus.CALLED));
        s.setStatus(StageStatus.IN_SERVICE);
        s.setStartedAt(LocalDateTime.now());
        audit.record("SERVICE_STARTED", "STAGE", s.getId(), s.getTokenNumber());
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return console(s.getCounter().getId());
    }

    public CounterConsole complete(Long stageId, String notes) {
        JourneyStage s = stageAtMyCounter(stageId, StageStatus.ACTIVE_AT_COUNTER);
        LocalDateTime now = LocalDateTime.now();
        if (s.getStartedAt() == null) {
            s.setStartedAt(s.getCalledAt() != null ? s.getCalledAt() : now);
        }
        s.setStatus(StageStatus.COMPLETED);
        s.setCompletedAt(now);
        if (notes != null && !notes.isBlank()) {
            s.setNotes(notes.trim());
        }
        Long counterId = s.getCounter().getId();
        audit.record("SERVICE_COMPLETED", "STAGE", s.getId(), s.getTokenNumber());
        eta.invalidate(s.getDepartment().getId());
        engine.onStageSatisfied(s);
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return console(counterId);
    }

    /** Skips a stage (service not needed). Dependants are released as if it were completed. */
    public StageResponse skip(Long stageId, String reason) {
        CurrentUser me = CurrentUser.get();
        JourneyStage s = loadStage(stageId);
        if (s.getStatus().isTerminal()) {
            throw Errors.conflict("STAGE_CLOSED", "This stage is already " + s.getStatus());
        }
        if (StageStatus.ACTIVE_AT_COUNTER.contains(s.getStatus())) {
            requireOperator(me, s.getCounter());
        } else {
            requireDepartmentAccess(me, s.getDepartment().getId());
        }
        if (s.getStatus() == StageStatus.LOCKED && !me.isAdmin()) {
            throw Errors.forbidden("Only an administrator can skip a stage that has not started yet");
        }
        s.setStatus(StageStatus.SKIPPED);
        s.setCompletedAt(LocalDateTime.now());
        s.setStatusReason(reason);
        audit.record("STAGE_SKIPPED", "STAGE", s.getId(), s.getTokenNumber() + ": " + reason);
        engine.onStageSatisfied(s);
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return JourneyViewService.toStage(s, null, null);
    }

    public CounterConsole noShow(Long stageId) {
        JourneyStage s = stageAtMyCounter(stageId, EnumSet.of(StageStatus.CALLED));
        Long counterId = s.getCounter().getId();
        s.setStatus(StageStatus.NO_SHOW);
        s.setStatusReason("Did not respond after " + (s.getRecallCount() + 1) + " call(s)");
        s.setCounter(null);
        s.setServedBy(null);
        audit.record("TICKET_NO_SHOW", "STAGE", s.getId(), s.getTokenNumber());
        notifications.notify(s.getJourney().getCustomer().getId(), NotificationType.NO_SHOW,
                "Missed call: " + s.getTokenNumber(),
                "You were called at " + s.getDepartment().getName()
                        + " but did not arrive. Use 'Rejoin queue' in your dashboard or ask at the front desk.",
                s.getJourney().getId());
        mail.missed(s);
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return console(counterId);
    }

    /** Puts a no-show ticket back at the end of the line. Allowed for the customer themselves and staff. */
    public StageResponse requeue(Long stageId) {
        CurrentUser me = CurrentUser.get();
        JourneyStage s = loadStage(stageId);
        if (me.isCustomer()) {
            if (!s.getJourney().getCustomer().getId().equals(me.id())) {
                throw Errors.forbidden("This is not your ticket");
            }
        } else {
            requireDepartmentAccess(me, s.getDepartment().getId());
        }
        if (s.getStatus() != StageStatus.NO_SHOW) {
            throw Errors.conflict("NOT_NO_SHOW", "Only missed tickets can rejoin the queue");
        }
        lockDepartment(s.getDepartment().getId());
        s.setStatus(StageStatus.WAITING);
        s.setQueuedAt(LocalDateTime.now());
        s.setCalledAt(null);
        s.setRecallCount(0);
        s.setStatusReason("Rejoined the queue");
        allocation.assign(s);
        audit.record("TICKET_REQUEUED", "STAGE", s.getId(), s.getTokenNumber());
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return JourneyViewService.toStage(s, null, null);
    }

    /** Moves a ticket to another counter of the same department, keeping its original place in line. */
    public StageResponse transfer(Long stageId, Long targetCounterId, String reason) {
        CurrentUser me = CurrentUser.get();
        JourneyStage s = loadStage(stageId);
        if (StageStatus.ACTIVE_AT_COUNTER.contains(s.getStatus())) {
            requireOperator(me, s.getCounter());
        } else if (s.getStatus() == StageStatus.WAITING) {
            requireDepartmentAccess(me, s.getDepartment().getId());
        } else {
            throw Errors.conflict("NOT_TRANSFERABLE", "Only waiting or active tickets can be transferred");
        }
        ServiceCounter target = loadCounter(targetCounterId);
        if (!target.getDepartment().getId().equals(s.getDepartment().getId())) {
            throw Errors.badRequest("OTHER_DEPARTMENT",
                    "Transfers are within a department. Use a referral to send the customer to another department.");
        }
        if (target.getStatus() != CounterStatus.OPEN || !target.isActive()) {
            throw Errors.conflict("TARGET_NOT_OPEN", target.getName() + " is not open");
        }
        if (!target.canServe(s.getService())) {
            throw Errors.conflict("SERVICE_NOT_SUPPORTED", target.getName() + " does not provide " + s.getService().getName());
        }
        lockDepartment(s.getDepartment().getId());
        s.setStatus(StageStatus.WAITING);
        s.setCounter(target);
        s.setCalledAt(null);
        s.setStartedAt(null);
        s.setServedBy(null);
        s.setStatusReason(reason == null || reason.isBlank() ? "Transferred to " + target.getName() : reason);
        audit.record("TICKET_TRANSFERRED", "STAGE", s.getId(), s.getTokenNumber() + " -> " + target.getName());
        notifications.notify(s.getJourney().getCustomer().getId(), NotificationType.TRANSFERRED,
                "Moved to " + target.getName(),
                "Your token " + s.getTokenNumber() + " will now be served at " + target.getName()
                        + ". You keep your place in line.", s.getJourney().getId());
        engine.publishQueueChange(s.getJourney().getId(), s.getDepartment().getId());
        return JourneyViewService.toStage(s, null, null);
    }

    /**
     * Adds a new stage to the journey during service (e.g. the doctor orders an X-ray). The new stage starts
     * after the current one; optionally later stages also wait for it.
     */
    public StageResponse refer(Long stageId, ReferralRequest req) {
        JourneyStage current = stageAtMyCounter(stageId, StageStatus.ACTIVE_AT_COUNTER);
        Journey j = current.getJourney();
        ServiceOffering svc = services.findWithDepartmentById(req.serviceId())
                .orElseThrow(() -> Errors.notFound("Service", req.serviceId()));
        if (!svc.isActive() || !svc.getDepartment().isActive()) {
            throw Errors.conflict("SERVICE_UNAVAILABLE", svc.getName() + " is currently unavailable");
        }
        JourneyStage added = new JourneyStage();
        added.setJourney(j);
        added.setService(svc);
        added.setDepartment(svc.getDepartment());
        added.setStepOrder(current.getStepOrder());
        added.setPriorityRank(j.getPriority().rank());
        added.setReferredFrom(current);
        added.setNotes(req.notes());
        added.getPrerequisites().add(current);
        j.getStages().add(added);
        stages.save(added);
        if (req.blocksDownstream() == null || req.blocksDownstream()) {
            for (JourneyStage dependant : stages.findDependents(current.getId())) {
                if (dependant.getStatus() == StageStatus.LOCKED && !dependant.getId().equals(added.getId())) {
                    dependant.getPrerequisites().add(added);
                }
            }
        }
        audit.record("REFERRAL_ADDED", "JOURNEY", j.getId(), j.getReferenceNo() + " + " + svc.getCode()
                + " (from " + current.getTokenNumber() + ")");
        notifications.notify(j.getCustomer().getId(), NotificationType.INFO, "Added to your visit: " + svc.getName(),
                svc.getName() + " at " + svc.getDepartment().getName()
                        + " has been added to your request. It will open once your current step is finished.", j.getId());
        engine.publishQueueChange(j.getId(), current.getDepartment().getId());
        return JourneyViewService.toStage(added, null, null);
    }

    public JourneyResponse changePriority(Long journeyId, Priority priority) {
        CurrentUser me = CurrentUser.get();
        if (me.isCustomer()) {
            throw Errors.forbidden("Only staff can change priority");
        }
        Journey j = journeys.findById(journeyId).orElseThrow(() -> Errors.notFound("Journey", journeyId));
        if (j.getStatus() != JourneyStatus.ACTIVE) {
            throw Errors.conflict("JOURNEY_NOT_ACTIVE", "Journey is " + j.getStatus());
        }
        j.setPriority(priority);
        Set<Long> depts = new HashSet<>();
        for (JourneyStage s : j.getStages()) {
            if (!s.getStatus().isTerminal()) {
                s.setPriorityRank(priority.rank());
                depts.add(s.getDepartment().getId());
            }
        }
        audit.record("PRIORITY_CHANGED", "JOURNEY", j.getId(), j.getReferenceNo() + " -> " + priority);
        engine.publishQueueChange(j.getId(), depts.toArray(Long[]::new));
        return views.toResponse(j);
    }

    // ================================================================ console (read model)

    @Transactional(readOnly = true)
    public CounterConsole console(Long counterId) {
        CurrentUser me = CurrentUser.get();
        ServiceCounter c = loadCounter(counterId);
        requireDepartmentAccess(me, c.getDepartment().getId());
        QueueSnapshot snap = snapshots.forDepartment(c.getDepartment().getId());
        Set<Long> busy = stages.findBusyCustomerIds();
        Optional<JourneyStage> current = snap.active().stream()
                .filter(s -> s.getCounter() != null && s.getCounter().getId().equals(c.getId()))
                .findFirst();
        List<QueueTicket> assigned = snap.waiting().stream()
                .filter(s -> s.getCounter() != null && s.getCounter().getId().equals(c.getId()))
                .map(s -> snap.toTicket(s, busy)).toList();
        List<QueueTicket> all = snap.waiting().stream().map(s -> snap.toTicket(s, busy)).toList();
        LocalDateTime since = LocalDate.now().atStartOfDay();
        List<Object[]> times = stages.findCounterServiceTimes(c.getId(), since);
        double avg = times.stream()
                .mapToDouble(r -> Duration.between((LocalDateTime) r[0], (LocalDateTime) r[1]).toSeconds() / 60.0)
                .average().orElse(0);
        return new CounterConsole(CounterAdminService.toResponse(c),
                current.map(s -> snap.toTicket(s, busy)).orElse(null),
                current.map(s -> views.toResponse(s.getJourney())).orElse(null),
                assigned, all, new CounterStats(times.size(), Math.round(avg * 10) / 10.0));
    }

    @Transactional(readOnly = true)
    public Optional<CounterResponse> operatingCounter() {
        return counters.findByOperatorIdAndStatusIn(CurrentUser.get().id(), OPERATING).stream().findFirst()
                .map(c -> CounterAdminService.toResponse(loadCounter(c.getId())));
    }

    // ================================================================ helpers

    private ServiceCounter loadCounter(Long id) {
        return counters.findDetailedById(id).orElseThrow(() -> Errors.notFound("Counter", id));
    }

    private JourneyStage loadStage(Long id) {
        return stages.findDetailedById(id).orElseThrow(() -> Errors.notFound("Stage", id));
    }

    private void lockDepartment(Long departmentId) {
        departments.lockById(departmentId).orElseThrow(() -> Errors.notFound("Department", departmentId));
    }

    private ServiceCounter operatedCounter(Long counterId, CounterStatus required) {
        ServiceCounter c = loadCounter(counterId);
        requireOperator(CurrentUser.get(), c);
        if (c.getStatus() != required) {
            throw Errors.conflict("COUNTER_" + c.getStatus(), c.getName() + " is " + c.getStatus().name().toLowerCase()
                    + (required == CounterStatus.OPEN ? " — open or resume it first" : ""));
        }
        return c;
    }

    private JourneyStage stageAtMyCounter(Long stageId, Set<StageStatus> allowed) {
        JourneyStage s = loadStage(stageId);
        if (!allowed.contains(s.getStatus())) {
            throw Errors.conflict("INVALID_STAGE_STATUS", "Ticket " + s.getTokenNumber() + " is " + s.getStatus());
        }
        if (s.getCounter() == null) {
            throw Errors.conflict("NO_COUNTER", "Ticket is not at a counter");
        }
        requireOperator(CurrentUser.get(), s.getCounter());
        return s;
    }

    private void requireIdle(ServiceCounter c) {
        if (!stages.findByCounterAndStatuses(c.getId(), StageStatus.ACTIVE_AT_COUNTER).isEmpty()) {
            throw Errors.conflict("COUNTER_BUSY", "Finish, transfer or mark the current customer as no-show first");
        }
    }

    private void requireOperator(CurrentUser me, ServiceCounter c) {
        if (me.isAdmin()) {
            return;
        }
        if (c == null || c.getOperator() == null || !c.getOperator().getId().equals(me.id())) {
            throw Errors.forbidden("You are not operating this counter");
        }
    }

    private void requireDepartmentAccess(CurrentUser me, Long departmentId) {
        if (me.isAdmin()) {
            return;
        }
        if (me.isStaff()) {
            User u = users.findWithDepartmentById(me.id()).orElseThrow(() -> Errors.notFound("User", me.id()));
            if (u.getDepartment() != null && u.getDepartment().getId().equals(departmentId)) {
                return;
            }
        }
        throw Errors.forbidden("You do not have access to this department");
    }
}
