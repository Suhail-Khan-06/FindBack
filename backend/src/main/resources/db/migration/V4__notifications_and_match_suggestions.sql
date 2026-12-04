-- Persistent in-app notifications.
CREATE TABLE notifications (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(30)  NOT NULL,
    title       VARCHAR(140) NOT NULL,
    body        VARCHAR(500) NOT NULL,
    link        VARCHAR(200),
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_notifications_user_created ON notifications (user_id, created_at DESC, id DESC);
-- Small partial index: the unread badge is polled frequently.
CREATE INDEX ix_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- Pairs the matching engine has already announced, so owners are notified once per pair.
CREATE TABLE match_suggestions (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lost_report_id   BIGINT        NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    found_report_id  BIGINT        NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    score            NUMERIC(5, 4) NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ux_match_pair UNIQUE (lost_report_id, found_report_id),
    CONSTRAINT ck_match_score CHECK (score >= 0 AND score <= 1)
);
CREATE INDEX ix_match_found ON match_suggestions (found_report_id);
