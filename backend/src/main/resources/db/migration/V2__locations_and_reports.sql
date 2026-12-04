-- Campus locations: reference data with planar coordinates (metres from the main gate) so the
-- matching engine can score location proximity. Edit or extend this table to model another campus.
CREATE TABLE campus_locations (
    code                VARCHAR(40) PRIMARY KEY,
    name                VARCHAR(80) NOT NULL,
    zone                VARCHAR(40) NOT NULL,
    x_meters            INTEGER,
    y_meters            INTEGER,
    sort_order          INTEGER     NOT NULL,
    collection_point    BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_location_coordinates CHECK ((x_meters IS NULL) = (y_meters IS NULL))
);

INSERT INTO campus_locations (code, name, zone, x_meters, y_meters, sort_order, collection_point) VALUES
    ('MAIN_GATE',      'Main Gate & Security Desk', 'Entrance',     0,   0,  10, TRUE),
    ('BUS_STOP',       'Campus Bus Stop',           'Entrance',    60,  40,  20, FALSE),
    ('PARKING',        'Visitor Parking',           'Entrance',   120, -50,  30, FALSE),
    ('ADMIN_BLOCK',    'Administrative Block',      'Academic',   200, 150,  40, TRUE),
    ('LIBRARY',        'Central Library',           'Academic',   320, 220,  50, TRUE),
    ('ACADEMIC_A',     'Academic Block A',          'Academic',   420, 160,  60, FALSE),
    ('ACADEMIC_B',     'Academic Block B',          'Academic',   450, 300,  70, FALSE),
    ('LAB_COMPLEX',    'Computer Lab Complex',      'Academic',   540, 230,  80, FALSE),
    ('AUDITORIUM',     'Auditorium',                'Academic',   300, 380,  90, FALSE),
    ('CAFE',           'Coffee Kiosk',              'Commons',    250, 300, 100, FALSE),
    ('CANTEEN',        'Central Canteen',           'Commons',    380, 450, 110, FALSE),
    ('HEALTH_CENTRE',  'Health Centre',             'Commons',    500, 600, 120, FALSE),
    ('SPORTS_COMPLEX', 'Sports Complex',            'Sports',     650, 520, 130, FALSE),
    ('FOOTBALL_GROUND','Football Ground',           'Sports',     720, 420, 140, FALSE),
    ('HOSTEL_1',       'Hostel Block 1',            'Residential',820, 650, 150, FALSE),
    ('HOSTEL_2',       'Hostel Block 2',            'Residential',700, 760, 160, FALSE),
    ('HOSTEL_MESS',    'Hostel Mess',               'Residential',780, 720, 170, FALSE),
    ('OTHER',          'Other / not sure',          'Other',     NULL, NULL, 999, FALSE);

CREATE TABLE reports (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id              BIGINT        NOT NULL REFERENCES users (id),
    type                  VARCHAR(8)    NOT NULL,
    status                VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    title                 VARCHAR(100)  NOT NULL,
    category              VARCHAR(20)   NOT NULL,
    brand                 VARCHAR(60),
    color                 VARCHAR(20),
    description           VARCHAR(2000) NOT NULL,
    location_code         VARCHAR(40)   NOT NULL REFERENCES campus_locations (code),
    location_detail       VARCHAR(120),
    occurred_at           TIMESTAMPTZ   NOT NULL,
    time_known            BOOLEAN       NOT NULL DEFAULT TRUE,
    photo_key             VARCHAR(80),
    verification_question VARCHAR(200),
    private_notes         VARCHAR(1000),
    status_note           VARCHAR(300),
    resolved_at           TIMESTAMPTZ,
    version               BIGINT        NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- Weighted full-text document: title (A) > brand (B) > description (C).
    search_vector         TSVECTOR GENERATED ALWAYS AS (
                              setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
                              setweight(to_tsvector('english', coalesce(brand, '')), 'B') ||
                              setweight(to_tsvector('english', coalesce(description, '')), 'C')) STORED,
    CONSTRAINT ck_reports_type CHECK (type IN ('LOST', 'FOUND')),
    CONSTRAINT ck_reports_status CHECK (status IN ('ACTIVE', 'HANDOVER_PENDING', 'RETURNED', 'CLOSED', 'ARCHIVED', 'REMOVED')),
    CONSTRAINT ck_reports_category CHECK (category IN ('WALLETS', 'ID_CARDS', 'KEYS', 'ELECTRONICS', 'BAGS', 'CLOTHING', 'BOOKS', 'ACCESSORIES', 'OTHER')),
    CONSTRAINT ck_reports_color CHECK (color IS NULL OR color IN ('BLACK', 'WHITE', 'GREY', 'SILVER', 'GOLD', 'BLUE', 'RED', 'GREEN', 'YELLOW', 'ORANGE', 'PINK', 'PURPLE', 'BROWN', 'BEIGE', 'MULTICOLOR')),
    -- Only finders set an ownership-verification question.
    CONSTRAINT ck_reports_question_only_found CHECK (type = 'FOUND' OR verification_question IS NULL)
);

-- Browse/search access paths. Public listings always filter on (type, status).
CREATE INDEX ix_reports_browse_created  ON reports (type, status, created_at DESC, id DESC);
CREATE INDEX ix_reports_browse_occurred ON reports (type, status, occurred_at DESC);
CREATE INDEX ix_reports_category        ON reports (category, type, status);
CREATE INDEX ix_reports_location        ON reports (location_code);
CREATE INDEX ix_reports_owner           ON reports (owner_id, created_at DESC);
CREATE INDEX ix_reports_search          ON reports USING GIN (search_vector);
