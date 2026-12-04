-- Community flags on reports, reviewed by moderators.
CREATE TABLE report_flags (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_id        BIGINT       NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    reporter_id      BIGINT       NOT NULL REFERENCES users (id),
    reason           VARCHAR(20)  NOT NULL,
    details          VARCHAR(500),
    status           VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    resolved_by      BIGINT       REFERENCES users (id),
    resolution_note  VARCHAR(300),
    resolved_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_flags_reason CHECK (reason IN ('SPAM', 'INAPPROPRIATE', 'SUSPICIOUS', 'DUPLICATE', 'PRIVACY', 'OTHER')),
    CONSTRAINT ck_flags_status CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED'))
);
CREATE UNIQUE INDEX ux_flags_one_open_per_reporter ON report_flags (report_id, reporter_id) WHERE status = 'OPEN';
CREATE INDEX ix_flags_status ON report_flags (status, created_at DESC);

-- Append-only audit trail of security- and workflow-relevant events. Never stores private answers.
CREATE TABLE audit_events (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_id     BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    action       VARCHAR(40)  NOT NULL,
    target_type  VARCHAR(20)  NOT NULL,
    target_id    BIGINT,
    details      VARCHAR(500),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_created ON audit_events (created_at DESC, id DESC);
CREATE INDEX ix_audit_target ON audit_events (target_type, target_id);
