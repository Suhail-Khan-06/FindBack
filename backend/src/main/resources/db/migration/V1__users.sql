-- Users and roles. Emails are stored lower-cased; the unique index guards case-insensitive duplicates.
CREATE TABLE users (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email             VARCHAR(254) NOT NULL,
    password_hash     VARCHAR(100) NOT NULL,
    display_name      VARCHAR(60)  NOT NULL,
    role              VARCHAR(16)  NOT NULL DEFAULT 'USER',
    status            VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    suspension_reason VARCHAR(300),
    last_login_at     TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);

CREATE UNIQUE INDEX ux_users_email_lower ON users (lower(email));
