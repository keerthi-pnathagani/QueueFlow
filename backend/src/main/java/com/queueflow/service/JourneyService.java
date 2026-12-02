package com.queueflow.service;

import com.queueflow.common.PageResponse;
import com.queueflow.common.exception.Errors;
import com.queueflow.domain.*;
import com.queueflow.dto.JourneyDtos.*;
import com.queueflow.engine.JourneyViewService;
import com.queueflow.engine.OrchestrationEngine;
import com.queueflow.repository.JourneyRepository;
import com.queueflow.repository.JourneyStageRepository;
import com.queueflow.repository.UserRepository;
import com.queueflow.security.CurrentUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Application service behind the journey endpoints: creation, lookup, history and cancellation. */
@Service
public class JourneyService {

    private final JourneyRepository journeys;
    private final JourneyStageRepository stages;
    private final UserRepository users;
    private final WorkflowService workflows;
    private final UserService userService;
    private final OrchestrationEngine engine;
    private final JourneyViewService views;

    public JourneyService(JourneyRepository journeys, JourneyStageRepository stages, UserRepository users,
                          WorkflowService workflows, UserService userService, OrchestrationEngine engine,
                          JourneyViewService views) {
        this.journeys = journeys;
        this.stages = stages;
        this.users = users;
        this.workflows = workflows;
        this.userService = userService;
        this.engine = engine;
        this.views = views;
    }

    /** A customer starts a journey for themselves (online channel). */
    @Transactional
    public JourneyResponse startOwn(CreateJourneyRequest req) {
        CurrentUser me = CurrentUser.get();
        if (!me.isCustomer()) {
            throw Errors.forbidden("Staff should use walk-in registration to create a request for a customer");
        }
        User customer = users.findById(me.id()).orElseThrow(() -> Errors.notFound("User", me.id()));
        Journey j = engine.startJourney(workflows.find(req.workflowId()), customer, Priority.NORMAL,
                JourneyChannel.ONLINE, req.notes(), customer);
        return views.toResponse(j);
    }

    /** Staff registers a walk-in visitor (existing or new customer) and may set a priority. */
    @Transactional
    public JourneyResponse startWalkIn(WalkInJourneyRequest req) {
        CurrentUser me = CurrentUser.get();
        User customer;
        if (req.customerId() != null) {
            customer = users.findById(req.customerId()).orElseThrow(() -> Errors.notFound("Customer", req.customerId()));
            if (customer.getRole() != Role.CUSTOMER || !customer.isActive()) {
                throw Errors.badRequest("NOT_A_CUSTOMER", "Selected user is not an active customer");
            }
        } else if (req.newCustomer() != null) {
            customer = userService.createWalkInCustomer(req.newCustomer());
        } else {
            throw Errors.badRequest("CUSTOMER_REQUIRED", "Select an existing customer or enter the new customer's details");
        }
        User staff = users.getReferenceById(me.id());
        Journey j = engine.startJourney(workflows.find(req.workflowId()), customer,
                req.priority() == null ? Priority.NORMAL : req.priority(), JourneyChannel.WALK_IN, req.notes(), staff);
        return views.toResponse(j);
    }

    @Transactional(readOnly = true)
    public List<JourneyResponse> myActive() {
        return journeys.findByCustomerIdAndStatusOrderByCreatedAtDesc(CurrentUser.get().id(), JourneyStatus.ACTIVE)
                .stream().map(views::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<JourneySummary> myHistory() {
        return journeys.findByCustomerIdOrderByCreatedAtDesc(CurrentUser.get().id()).stream()
                .map(j -> views.toSummary(j, stages.findByJourneyIdOrderByStepOrderAscIdAsc(j.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public JourneyResponse get(Long id) {
        Journey j = journeys.findById(id).orElseThrow(() -> Errors.notFound("Journey", id));
        requireAccess(j);
        return views.toResponse(j);
    }

    @Transactional(readOnly = true)
    public JourneyResponse getByReference(String ref) {
        Journey j = journeys.findByReferenceNoIgnoreCase(ref.trim())
                .orElseThrow(() -> Errors.notFound("Journey", ref));
        requireAccess(j);
        return views.toResponse(j);
    }

    @Transactional(readOnly = true)
    public PageResponse<JourneySummary> search(JourneyStatus status, String q, LocalDate from, LocalDate to,
                                               int page, int size) {
        return PageResponse.of(journeys.search(status, AuditService.blankToNull(q),
                        from != null ? from.atStartOfDay() : null, to != null ? to.plusDays(1).atStartOfDay() : null,
                        PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"))),
                j -> views.toSummary(j, stages.findByJourneyIdOrderByStepOrderAscIdAsc(j.getId())));
    }

    @Transactional
    public JourneyResponse cancel(Long id, String reason) {
        Journey j = journeys.findById(id).orElseThrow(() -> Errors.notFound("Journey", id));
        requireAccess(j);
        CurrentUser me = CurrentUser.get();
        String why = reason == null || reason.isBlank()
                ? (me.isCustomer() ? "Cancelled by customer" : "Cancelled by staff") : reason.trim();
        engine.terminate(j, JourneyStatus.CANCELLED, why);
        return views.toResponse(j);
    }

    private void requireAccess(Journey j) {
        CurrentUser me = CurrentUser.get();
        if (me.isCustomer() && !j.getCustomer().getId().equals(me.id())) {
            throw Errors.forbidden("This request belongs to another customer");
        }
    }
}
