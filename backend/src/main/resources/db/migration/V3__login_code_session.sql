-- F-002 T-4: technical security tables (ADR-007 section 2). They are not JPA entities: no soft delete, no version,
-- no audit columns, only their store class touches them. Rows are really deleted after the retention time.

-- Login codes. Numbers and addresses are stored only as HMAC-SHA256 (key HSP_AUTH_HASH_KEY), the code as an HMAC over
-- the row id and the code. A row exists for EVERY valid number, so unknown numbers behave like known ones (BR-7).
CREATE TABLE login_code (
    id           uuid        PRIMARY KEY,
    mobile_hash  char(64)    NOT NULL,
    address_hash char(64)    NOT NULL,
    code_hash    char(64)    NOT NULL,
    deliverable  boolean     NOT NULL,
    attempts     smallint    NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL,
    expires_at   timestamptz NOT NULL,
    used_at      timestamptz NULL
);
CREATE INDEX ix_login_code_mobile  ON login_code (mobile_hash, created_at DESC);
CREATE INDEX ix_login_code_address ON login_code (address_hash, created_at);

CREATE TABLE login_session (
    id           uuid        PRIMARY KEY,
    person_id    uuid        NOT NULL REFERENCES person (id),
    member_id    uuid        NOT NULL REFERENCES society_member (id),
    society_id   uuid        NOT NULL REFERENCES society (id),
    client       varchar(10) NOT NULL CHECK (client IN ('WEB', 'MOBILE')),
    created_at   timestamptz NOT NULL,
    last_used_at timestamptz NOT NULL,
    expires_at   timestamptz NOT NULL,
    ended_at     timestamptz NULL,
    end_reason   varchar(30) NULL
);
CREATE INDEX ix_login_session_person ON login_session (person_id) WHERE ended_at IS NULL;

-- Renewal tokens: only the SHA-256 of the token is stored. Each use makes the next one (rotation, ADR-006).
CREATE TABLE refresh_token (
    id         uuid        PRIMARY KEY,
    session_id uuid        NOT NULL REFERENCES login_session (id) ON DELETE CASCADE,
    token_hash char(64)    NOT NULL,
    created_at timestamptz NOT NULL,
    used_at    timestamptz NULL
);
CREATE UNIQUE INDEX ux_refresh_token_hash ON refresh_token (token_hash);
CREATE INDEX ix_refresh_token_session ON refresh_token (session_id);
