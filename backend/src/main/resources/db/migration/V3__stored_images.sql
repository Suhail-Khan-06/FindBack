-- Image bytes for the "database" storage backend (used when the host has no persistent disk).
CREATE TABLE stored_images (
    key          VARCHAR(80) PRIMARY KEY,
    content_type VARCHAR(40) NOT NULL,
    data         BYTEA       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
