package com.queueflow.mail;

import com.queueflow.common.PageResponse;
import com.queueflow.common.exception.Errors;
import com.queueflow.config.AppProperties;
import com.queueflow.domain.EmailMessage;
import com.queueflow.domain.EmailMessage.Status;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Transactional email outbox.
 * <ol>
 *   <li>{@link #queue} stores the message in the caller's transaction (rolled back together with it).</li>
 *   <li>After commit, the message is sent asynchronously.</li>
 *   <li>Failures are retried with exponential backoff by a scheduler, up to {@code max-attempts}.</li>
 * </ol>
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final com.queueflow.repository.EmailMessageRepository repository;
    private final JavaMailSender mailSender;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final AppProperties.Mail cfg;

    /** Published inside the business transaction; handled after it commits. */
    public record EmailQueued(Long id) {
    }

    public EmailService(com.queueflow.repository.EmailMessageRepository repository, JavaMailSender mailSender,
                        ApplicationEventPublisher events, PlatformTransactionManager txManager, AppProperties props) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.events = events;
        this.tx = new TransactionTemplate(txManager);
        this.cfg = props.mail();
    }

    @Transactional
    public EmailMessage queue(String to, String toName, Long userId, String category, String subject, String html) {
        EmailMessage m = repository.save(new EmailMessage(to, toName, userId, category, subject, html));
        if (!cfg.enabled()) {
            m.setStatus(Status.SKIPPED);
            m.setLastError("Email sending is disabled (queueflow.mail.enabled=false)");
        } else {
            events.publishEvent(new EmailQueued(m.getId()));
        }
        return m;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onQueued(EmailQueued event) {
        deliver(event.id());
    }

    /** Retries due messages and releases messages stuck in SENDING. */
    @Scheduled(fixedDelayString = "${queueflow.mail.retry-interval-ms:30000}", initialDelay = 15000)
    public void retryDue() {
        if (!cfg.enabled()) {
            return;
        }
        List<Long> due = tx.execute(s -> {
            repository.releaseStuck(LocalDateTime.now().minusMinutes(5));
            return repository.findDue(cfg.maxAttempts(), LocalDateTime.now(), PageRequest.of(0, 50));
        });
        if (due != null) {
            due.forEach(this::deliver);
        }
    }

    /** Sends one message if this caller wins the claim. Never throws. */
    public void deliver(Long id) {
        Integer claimed = tx.execute(s -> repository.claim(id, LocalDateTime.now()));
        if (claimed == null || claimed == 0) {
            return; // already sent, being sent elsewhere, or skipped
        }
        EmailMessage m = tx.execute(s -> repository.findById(id).orElse(null));
        if (m == null) {
            return;
        }
        String error = null;
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(cfg.fromAddress(), cfg.fromName(), StandardCharsets.UTF_8.name()));
            helper.setTo(m.getRecipientName() != null
                    ? new InternetAddress(m.getRecipient(), m.getRecipientName(), StandardCharsets.UTF_8.name())
                    : new InternetAddress(m.getRecipient()));
            helper.setSubject(m.getSubject());
            helper.setText(m.getBodyHtml(), true);
            mailSender.send(mime);
        } catch (Exception e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        String finalError = error;
        tx.executeWithoutResult(s -> repository.findById(id).ifPresent(msg -> {
            msg.setAttempts(msg.getAttempts() + 1);
            if (finalError == null) {
                msg.setStatus(Status.SENT);
                msg.setSentAt(LocalDateTime.now());
                msg.setLastError(null);
            } else {
                msg.setStatus(Status.FAILED);
                msg.setLastError(finalError);
                // exponential backoff: 1, 2, 4, 8 ... minutes
                msg.setNextAttemptAt(LocalDateTime.now().plusMinutes(1L << Math.min(msg.getAttempts() - 1, 6)));
            }
        }));
        if (error == null) {
            log.debug("Email {} sent to {}", id, m.getRecipient());
        } else {
            log.warn("Email {} to {} failed (attempt {}): {}", id, m.getRecipient(), m.getAttempts() + 1, error);
        }
    }

    // ---------------------------------------------------------------- admin

    public record EmailLogItem(Long id, String recipient, String recipientName, String category, String subject,
                               Status status, int attempts, String lastError, LocalDateTime createdAt,
                               LocalDateTime sentAt) {
        static EmailLogItem from(EmailMessage m) {
            return new EmailLogItem(m.getId(), m.getRecipient(), m.getRecipientName(), m.getCategory(), m.getSubject(),
                    m.getStatus(), m.getAttempts(), m.getLastError(), m.getCreatedAt(), m.getSentAt());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<EmailLogItem> search(Status status, String q, int page, int size) {
        Set<Status> statuses = status == null ? EnumSet.allOf(Status.class) : EnumSet.of(status);
        return PageResponse.of(repository.search(statuses, q == null || q.isBlank() ? null : q.trim(),
                PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "id"))), EmailLogItem::from);
    }

    @Transactional(readOnly = true)
    public String body(Long id) {
        return repository.findById(id).map(EmailMessage::getBodyHtml).orElseThrow(() -> Errors.notFound("Email", id));
    }

    /** Re-sends a message (e.g. after it exhausted its retries) as a fresh outbox entry. */
    @Transactional
    public EmailLogItem resend(Long id) {
        EmailMessage original = repository.findById(id).orElseThrow(() -> Errors.notFound("Email", id));
        return EmailLogItem.from(queue(original.getRecipient(), original.getRecipientName(), original.getUserId(),
                original.getCategory(), original.getSubject(), original.getBodyHtml()));
    }
}
