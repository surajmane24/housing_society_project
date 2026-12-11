-- F-002 fix round FR-2 (SEC-13, design 14.3): one row per wrong login code, to limit wrong codes per network address.
-- Technical table like login_code (ADR-007 section 2): not a JPA entity, only LoginCodeStore touches it, no personal
-- data: the address is stored only as the keyed hash (HMAC-SHA256, HSP_AUTH_HASH_KEY). Rows are deleted after 48 hours.
CREATE TABLE login_failure (
    id           uuid        PRIMARY KEY,
    address_hash char(64)    NOT NULL,
    created_at   timestamptz NOT NULL
);
CREATE INDEX ix_login_failure_address ON login_failure (address_hash, created_at);
CREATE INDEX ix_login_failure_time    ON login_failure (created_at);
