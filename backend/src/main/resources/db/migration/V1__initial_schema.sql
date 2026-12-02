-- QueueFlow initial schema (MySQL 8 compatible; also runs on H2 in MySQL mode)

CREATE TABLE departments (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    code          VARCHAR(10)  NOT NULL,
    name          VARCHAR(100) NOT NULL,
    description   VARCHAR(500),
    location      VARCHAR(150),
    open_time     TIME,
    close_time    TIME,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    CONSTRAINT uk_departments_code UNIQUE (code)
);

CREATE TABLE users (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name      VARCHAR(120) NOT NULL,
    email          VARCHAR(150) NOT NULL,
    phone          VARCHAR(30),
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    department_id  BIGINT,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at  DATETIME(6),
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE TABLE services (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    department_id        BIGINT       NOT NULL,
    code                 VARCHAR(20)  NOT NULL,
    name                 VARCHAR(120) NOT NULL,
    description          VARCHAR(500),
    avg_service_minutes  INT          NOT NULL DEFAULT 5,
    target_wait_minutes  INT          NOT NULL DEFAULT 15,
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at           DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NOT NULL,
    CONSTRAINT uk_services_code UNIQUE (code),
    CONSTRAINT fk_services_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE TABLE counters (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    department_id  BIGINT       NOT NULL,
    code           VARCHAR(20)  NOT NULL,
    name           VARCHAR(100) NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'CLOSED',
    operator_id    BIGINT,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    status_changed_at DATETIME(6),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    CONSTRAINT uk_counters_dept_code UNIQUE (department_id, code),
    CONSTRAINT fk_counters_department FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT fk_counters_operator FOREIGN KEY (operator_id) REFERENCES users (id)
);

CREATE TABLE counter_services (
    counter_id BIGINT NOT NULL,
    service_id BIGINT NOT NULL,
    PRIMARY KEY (counter_id, service_id),
    CONSTRAINT fk_cs_counter FOREIGN KEY (counter_id) REFERENCES counters (id) ON DELETE CASCADE,
    CONSTRAINT fk_cs_service FOREIGN KEY (service_id) REFERENCES services (id) ON DELETE CASCADE
);

CREATE TABLE workflows (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    code         VARCHAR(30)  NOT NULL,
    name         VARCHAR(120) NOT NULL,
    description  VARCHAR(500),
    category     VARCHAR(60),
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    CONSTRAINT uk_workflows_code UNIQUE (code)
);

CREATE TABLE workflow_steps (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    workflow_id  BIGINT NOT NULL,
    service_id   BIGINT NOT NULL,
    step_order   INT    NOT NULL,
    CONSTRAINT fk_ws_workflow FOREIGN KEY (workflow_id) REFERENCES workflows (id) ON DELETE CASCADE,
    CONSTRAINT fk_ws_service FOREIGN KEY (service_id) REFERENCES services (id)
);

CREATE TABLE workflow_step_prerequisites (
    step_id               BIGINT NOT NULL,
    prerequisite_step_id  BIGINT NOT NULL,
    PRIMARY KEY (step_id, prerequisite_step_id),
    CONSTRAINT fk_wsp_step FOREIGN KEY (step_id) REFERENCES workflow_steps (id) ON DELETE CASCADE,
    CONSTRAINT fk_wsp_prereq FOREIGN KEY (prerequisite_step_id) REFERENCES workflow_steps (id) ON DELETE CASCADE
);

CREATE TABLE journeys (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference_no   VARCHAR(30)  NOT NULL,
    customer_id    BIGINT       NOT NULL,
    workflow_id    BIGINT,
    workflow_name  VARCHAR(120) NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    priority       VARCHAR(20)  NOT NULL,
    channel        VARCHAR(20)  NOT NULL,
    notes          VARCHAR(500),
    created_by_id  BIGINT,
    completed_at   DATETIME(6),
    cancelled_at   DATETIME(6),
    cancel_reason  VARCHAR(300),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    CONSTRAINT uk_journeys_reference UNIQUE (reference_no),
    CONSTRAINT fk_journeys_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_journeys_workflow FOREIGN KEY (workflow_id) REFERENCES workflows (id),
    CONSTRAINT fk_journeys_created_by FOREIGN KEY (created_by_id) REFERENCES users (id)
);
CREATE INDEX idx_journeys_status_created ON journeys (status, created_at);
CREATE INDEX idx_journeys_customer ON journeys (customer_id);

CREATE TABLE journey_stages (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    journey_id            BIGINT      NOT NULL,
    service_id            BIGINT      NOT NULL,
    department_id         BIGINT      NOT NULL,
    step_order            INT         NOT NULL,
    status                VARCHAR(20) NOT NULL,
    priority_rank         INT         NOT NULL DEFAULT 0,
    token_number          VARCHAR(20),
    counter_id            BIGINT,
    served_by_id          BIGINT,
    referred_from_id      BIGINT,
    queued_at             DATETIME(6),
    called_at             DATETIME(6),
    started_at            DATETIME(6),
    completed_at          DATETIME(6),
    recall_count          INT         NOT NULL DEFAULT 0,
    notes                 VARCHAR(1000),
    status_reason         VARCHAR(300),
    version               BIGINT      NOT NULL DEFAULT 0,
    created_at            DATETIME(6) NOT NULL,
    updated_at            DATETIME(6) NOT NULL,
    CONSTRAINT fk_js_journey FOREIGN KEY (journey_id) REFERENCES journeys (id),
    CONSTRAINT fk_js_service FOREIGN KEY (service_id) REFERENCES services (id),
    CONSTRAINT fk_js_department FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT fk_js_counter FOREIGN KEY (counter_id) REFERENCES counters (id),
    CONSTRAINT fk_js_served_by FOREIGN KEY (served_by_id) REFERENCES users (id),
    CONSTRAINT fk_js_referred_from FOREIGN KEY (referred_from_id) REFERENCES journey_stages (id)
);
CREATE INDEX idx_js_department_status ON journey_stages (department_id, status);
CREATE INDEX idx_js_counter_status ON journey_stages (counter_id, status);
CREATE INDEX idx_js_journey ON journey_stages (journey_id);
CREATE INDEX idx_js_completed ON journey_stages (completed_at);

CREATE TABLE journey_stage_prerequisites (
    stage_id               BIGINT NOT NULL,
    prerequisite_stage_id  BIGINT NOT NULL,
    PRIMARY KEY (stage_id, prerequisite_stage_id),
    CONSTRAINT fk_jsp_stage FOREIGN KEY (stage_id) REFERENCES journey_stages (id),
    CONSTRAINT fk_jsp_prereq FOREIGN KEY (prerequisite_stage_id) REFERENCES journey_stages (id)
);

CREATE TABLE daily_token_sequences (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    department_id  BIGINT NOT NULL,
    seq_date       DATE   NOT NULL,
    last_number    INT    NOT NULL DEFAULT 0,
    CONSTRAINT uk_dts_dept_date UNIQUE (department_id, seq_date),
    CONSTRAINT fk_dts_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE TABLE notifications (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    type        VARCHAR(30)  NOT NULL,
    title       VARCHAR(150) NOT NULL,
    message     VARCHAR(500) NOT NULL,
    journey_id  BIGINT,
    read_flag   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX idx_notifications_user_read ON notifications (user_id, read_flag);

CREATE TABLE audit_logs (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_id     BIGINT,
    actor_name   VARCHAR(120),
    action       VARCHAR(60)  NOT NULL,
    entity_type  VARCHAR(40)  NOT NULL,
    entity_id    BIGINT,
    details      VARCHAR(1000),
    created_at   DATETIME(6)  NOT NULL
);
CREATE INDEX idx_audit_created ON audit_logs (created_at);
