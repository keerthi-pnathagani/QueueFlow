-- Email notifications (transactional outbox), user email preference, self-service password reset

ALTER TABLE users ADD COLUMN email_notifications BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE email_outbox (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient        VARCHAR(150) NOT NULL,
    recipient_name   VARCHAR(120),
    user_id          BIGINT,
    category         VARCHAR(40)  NOT NULL,
    subject          VARCHAR(200) NOT NULL,
    body_html        MEDIUMTEXT   NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    attempts         INT          NOT NULL DEFAULT 0,
    last_error       VARCHAR(500),
    next_attempt_at  DATETIME(6),
    sent_at          DATETIME(6),
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    CONSTRAINT fk_email_user FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX idx_email_status_next ON email_outbox (status, next_attempt_at);
CREATE INDEX idx_email_created ON email_outbox (created_at);

CREATE TABLE password_reset_tokens (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  DATETIME(6) NOT NULL,
    used_at     DATETIME(6),
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_prt_hash UNIQUE (token_hash),
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users (id)
);
