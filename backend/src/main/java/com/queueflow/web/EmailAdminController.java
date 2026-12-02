package com.queueflow.web;

import com.queueflow.common.PageResponse;
import com.queueflow.domain.EmailMessage;
import com.queueflow.mail.DailyReportJob;
import com.queueflow.mail.EmailNotifier;
import com.queueflow.mail.EmailService;
import com.queueflow.mail.EmailService.EmailLogItem;
import com.queueflow.service.AuditService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Email log (outbox) monitoring and admin email tools. */
@RestController
@RequestMapping("/api/v1/admin/emails")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Emails", description = "Email log, resend, test email and daily report")
public class EmailAdminController {

    private final EmailService emails;
    private final EmailNotifier notifier;
    private final DailyReportJob dailyReport;
    private final AuditService audit;

    public EmailAdminController(EmailService emails, EmailNotifier notifier, DailyReportJob dailyReport,
                                AuditService audit) {
        this.emails = emails;
        this.notifier = notifier;
        this.dailyReport = dailyReport;
        this.audit = audit;
    }

    public record TestEmailRequest(@NotBlank @Email String to) {
    }

    @GetMapping
    public PageResponse<EmailLogItem> search(@RequestParam(required = false) EmailMessage.Status status,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "25") int size) {
        return emails.search(status, q, page, size);
    }

    /** Rendered email body, for preview in the admin UI. */
    @GetMapping(value = "/{id}/body", produces = MediaType.TEXT_HTML_VALUE)
    public String body(@PathVariable Long id) {
        return emails.body(id);
    }

    @PostMapping("/{id}/resend")
    @Transactional
    public EmailLogItem resend(@PathVariable Long id) {
        audit.record("EMAIL_RESENT", "EMAIL", id, null);
        return emails.resend(id);
    }

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    public void test(@Valid @RequestBody TestEmailRequest req) {
        audit.record("EMAIL_TEST", "EMAIL", null, req.to());
        notifier.test(req.to());
    }

    @PostMapping("/daily-report")
    @Transactional
    public Map<String, Integer> sendDailyReport() {
        audit.record("DAILY_REPORT_SENT", "EMAIL", null, "manual");
        return Map.of("recipients", dailyReport.send());
    }
}
