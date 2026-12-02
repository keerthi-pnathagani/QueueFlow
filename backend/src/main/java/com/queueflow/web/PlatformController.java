package com.queueflow.web;

import com.queueflow.common.PageResponse;
import com.queueflow.dto.AnalyticsDtos.Report;
import com.queueflow.dto.NotificationDtos.AuditLogResponse;
import com.queueflow.dto.NotificationDtos.NotificationResponse;
import com.queueflow.dto.NotificationDtos.UnreadCount;
import com.queueflow.dto.QueueDtos.DisplayBoard;
import com.queueflow.engine.OperationsQueryService;
import com.queueflow.security.CurrentUser;
import com.queueflow.service.AnalyticsService;
import com.queueflow.service.AuditService;
import com.queueflow.service.NotificationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/** Notifications, analytics, audit log and the public display board. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Platform", description = "Notifications, analytics, audit log, public display")
public class PlatformController {

    private final NotificationService notifications;
    private final AnalyticsService analytics;
    private final AuditService audit;
    private final OperationsQueryService operations;

    public PlatformController(NotificationService notifications, AnalyticsService analytics, AuditService audit,
                              OperationsQueryService operations) {
        this.notifications = notifications;
        this.analytics = analytics;
        this.audit = audit;
        this.operations = operations;
    }

    // ---- notifications (own)

    @GetMapping("/notifications")
    public List<NotificationResponse> notifications(@RequestParam(defaultValue = "30") int limit) {
        return notifications.list(CurrentUser.get().id(), limit);
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCount unreadCount() {
        return new UnreadCount(notifications.unreadCount(CurrentUser.get().id()));
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable Long id) {
        notifications.markRead(CurrentUser.get().id(), id);
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead() {
        notifications.markAllRead(CurrentUser.get().id());
    }

    // ---- analytics & audit (admin)

    @GetMapping("/analytics/report")
    @PreAuthorize("hasRole('ADMIN')")
    public Report report(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analytics.report(from, to);
    }

    @GetMapping("/analytics/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> export(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] body = analytics.exportCsv(from, to).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"queueflow-" + from + "_" + to + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<AuditLogResponse> auditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return audit.search(entityType, q, from, to, page, size);
    }

    // ---- public

    @GetMapping("/public/display")
    public DisplayBoard display(@RequestParam(required = false) Long departmentId) {
        return operations.displayBoard(departmentId);
    }
}
