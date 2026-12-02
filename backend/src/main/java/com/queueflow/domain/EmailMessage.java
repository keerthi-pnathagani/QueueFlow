package com.queueflow.domain;

import com.queueflow.common.BaseEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Transactional outbox row. Written in the same transaction as the business change, then delivered
 * asynchronously after commit and retried on failure, so a mail outage never breaks or rolls back a request.
 */
@Entity
@Table(name = "email_outbox")
public class EmailMessage extends BaseEntity {

    public enum Status { PENDING, SENDING, SENT, FAILED, SKIPPED }

    @Column(nullable = false, length = 150)
    private String recipient;

    @Column(name = "recipient_name", length = 120)
    private String recipientName;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(name = "body_html", nullable = false, length = 1_000_000)
    private String bodyHtml;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    protected EmailMessage() {
    }

    public EmailMessage(String recipient, String recipientName, Long userId, String category, String subject,
                        String bodyHtml) {
        this.recipient = recipient;
        this.recipientName = recipientName;
        this.userId = userId;
        this.category = category;
        this.subject = subject.length() > 200 ? subject.substring(0, 200) : subject;
        this.bodyHtml = bodyHtml;
        this.nextAttemptAt = LocalDateTime.now();
    }

    public String getRecipient() { return recipient; }
    public String getRecipientName() { return recipientName; }
    public Long getUserId() { return userId; }
    public String getCategory() { return category; }
    public String getSubject() { return subject; }
    public String getBodyHtml() { return bodyHtml; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) {
        this.lastError = lastError != null && lastError.length() > 500 ? lastError.substring(0, 500) : lastError;
    }
    public LocalDateTime getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(LocalDateTime nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
