package com.queueflow.web;

import com.queueflow.common.PageResponse;
import com.queueflow.domain.JourneyStatus;
import com.queueflow.dto.JourneyDtos.*;
import com.queueflow.engine.QueueOperationsService;
import com.queueflow.service.JourneyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/journeys")
@Tag(name = "Journeys", description = "Customer service journeys across departments")
public class JourneyController {

    private final JourneyService journeys;
    private final QueueOperationsService operations;

    public JourneyController(JourneyService journeys, QueueOperationsService operations) {
        this.journeys = journeys;
        this.operations = operations;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @ResponseStatus(HttpStatus.CREATED)
    public JourneyResponse start(@Valid @RequestBody CreateJourneyRequest req) {
        return journeys.startOwn(req);
    }

    @PostMapping("/walk-in")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    @ResponseStatus(HttpStatus.CREATED)
    public JourneyResponse walkIn(@Valid @RequestBody WalkInJourneyRequest req) {
        return journeys.startWalkIn(req);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<JourneyResponse> myActive() {
        return journeys.myActive();
    }

    @GetMapping("/my/history")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<JourneySummary> myHistory() {
        return journeys.myHistory();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public PageResponse<JourneySummary> search(
            @RequestParam(required = false) JourneyStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return journeys.search(status, q, from, to, page, size);
    }

    @GetMapping("/{id}")
    public JourneyResponse get(@PathVariable Long id) {
        return journeys.get(id);
    }

    @GetMapping("/reference/{referenceNo}")
    public JourneyResponse getByReference(@PathVariable String referenceNo) {
        return journeys.getByReference(referenceNo);
    }

    @PostMapping("/{id}/cancel")
    public JourneyResponse cancel(@PathVariable Long id, @Valid @RequestBody(required = false) ReasonRequest req) {
        return journeys.cancel(id, req == null ? null : req.reason());
    }

    @PatchMapping("/{id}/priority")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public JourneyResponse changePriority(@PathVariable Long id, @Valid @RequestBody PriorityRequest req) {
        return operations.changePriority(id, req.priority());
    }
}
