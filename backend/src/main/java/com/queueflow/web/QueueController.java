package com.queueflow.web;

import com.queueflow.dto.JourneyDtos.*;
import com.queueflow.dto.MasterDataDtos.CounterResponse;
import com.queueflow.dto.QueueDtos.CounterConsole;
import com.queueflow.dto.QueueDtos.DepartmentLoad;
import com.queueflow.dto.QueueDtos.QueueTicket;
import com.queueflow.engine.JourneyViewService;
import com.queueflow.engine.OperationsQueryService;
import com.queueflow.engine.QueueOperationsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Counter operations, the stage lifecycle and live queue monitoring. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Queue operations", description = "Counter console, calling customers and the stage lifecycle")
public class QueueController {

    private final QueueOperationsService ops;
    private final OperationsQueryService queries;
    private final JourneyViewService views;

    public QueueController(QueueOperationsService ops, OperationsQueryService queries, JourneyViewService views) {
        this.ops = ops;
        this.queries = queries;
        this.views = views;
    }

    // ---- counters

    @GetMapping("/counters/operating")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<CounterResponse> operatingCounter() {
        return ops.operatingCounter().map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/counters/{id}/console")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole console(@PathVariable Long id) {
        return ops.console(id);
    }

    @PostMapping("/counters/{id}/open")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole open(@PathVariable Long id) {
        return ops.openCounter(id);
    }

    @PostMapping("/counters/{id}/pause")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole pause(@PathVariable Long id) {
        return ops.pauseCounter(id);
    }

    @PostMapping("/counters/{id}/resume")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole resume(@PathVariable Long id) {
        return ops.resumeCounter(id);
    }

    @PostMapping("/counters/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole close(@PathVariable Long id) {
        return ops.closeCounter(id);
    }

    @PostMapping("/counters/{id}/call-next")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole callNext(@PathVariable Long id) {
        return ops.callNext(id);
    }

    @PostMapping("/counters/{id}/call/{stageId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole callSpecific(@PathVariable Long id, @PathVariable Long stageId) {
        return ops.callSpecific(id, stageId);
    }

    // ---- stages

    @PostMapping("/stages/{id}/recall")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole recall(@PathVariable Long id) {
        return ops.recall(id);
    }

    @PostMapping("/stages/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole start(@PathVariable Long id) {
        return ops.start(id);
    }

    @PostMapping("/stages/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole complete(@PathVariable Long id, @Valid @RequestBody(required = false) CompleteStageRequest req) {
        return ops.complete(id, req == null ? null : req.notes());
    }

    @PostMapping("/stages/{id}/no-show")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public CounterConsole noShow(@PathVariable Long id) {
        return ops.noShow(id);
    }

    @PostMapping("/stages/{id}/skip")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public StageResponse skip(@PathVariable Long id, @Valid @RequestBody(required = false) ReasonRequest req) {
        return ops.skip(id, req == null ? null : req.reason());
    }

    /** Customers may requeue their own missed ticket; staff may requeue any in their department. */
    @PostMapping("/stages/{id}/requeue")
    public StageResponse requeue(@PathVariable Long id) {
        return ops.requeue(id);
    }

    @PostMapping("/stages/{id}/transfer")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public StageResponse transfer(@PathVariable Long id, @Valid @RequestBody TransferRequest req) {
        return ops.transfer(id, req.targetCounterId(), req.reason());
    }

    @PostMapping("/stages/{id}/refer")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public StageResponse refer(@PathVariable Long id, @Valid @RequestBody ReferralRequest req) {
        return ops.refer(id, req);
    }

    // ---- monitoring

    @GetMapping("/queues/overview")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public List<DepartmentLoad> overview() {
        return queries.overview();
    }

    @GetMapping("/queues/departments/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public List<QueueTicket> departmentQueue(@PathVariable Long departmentId) {
        return queries.departmentQueue(departmentId);
    }
}
