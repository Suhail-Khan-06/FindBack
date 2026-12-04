-- Ownership claims on FOUND reports. The verification answer is private to the claimant,
-- the finder and moderators.
CREATE TABLE claims (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_id               BIGINT        NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    claimant_id             BIGINT        NOT NULL REFERENCES users (id),
    lost_report_id          BIGINT        REFERENCES reports (id) ON DELETE SET NULL,
    status                  VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    verification_answer     VARCHAR(500)  NOT NULL,
    supporting_details      VARCHAR(1000),
    decision_note           VARCHAR(300),
    decided_at              TIMESTAMPTZ,
    finder_confirmed_at     TIMESTAMPTZ,
    claimant_confirmed_at   TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    version                 BIGINT        NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_claims_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    CONSTRAINT ck_claims_completion CHECK (completed_at IS NULL
        OR (status = 'APPROVED' AND finder_confirmed_at IS NOT NULL AND claimant_confirmed_at IS NOT NULL))
);

-- Last line of defence against concurrent approvals: at most one APPROVED claim per item.
CREATE UNIQUE INDEX ux_claims_one_approved_per_report ON claims (report_id) WHERE status = 'APPROVED';
-- A person may hold only one open (pending or approved) claim per item.
CREATE UNIQUE INDEX ux_claims_one_open_per_claimant ON claims (report_id, claimant_id)
    WHERE status IN ('PENDING', 'APPROVED');
CREATE INDEX ix_claims_report ON claims (report_id, status);
CREATE INDEX ix_claims_claimant ON claims (claimant_id, created_at DESC);

-- Private conversation thread between claimant and finder, scoped to one claim.
CREATE TABLE claim_messages (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    claim_id    BIGINT        NOT NULL REFERENCES claims (id) ON DELETE CASCADE,
    sender_id   BIGINT        NOT NULL REFERENCES users (id),
    body        VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_claim_messages_claim ON claim_messages (claim_id, created_at, id);
