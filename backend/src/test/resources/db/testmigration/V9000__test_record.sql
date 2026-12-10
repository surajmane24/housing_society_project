-- TEST ONLY. Lives in src/test/resources, so it never reaches the production jar (AC-5.6).
-- Demonstrates the standard column block that every business table copies (docs/features/F-001-project-setup/02-design.md section 4).
CREATE TABLE test_record (
    id          uuid          PRIMARY KEY,
    society_id  uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000'),
    created_at  timestamptz   NOT NULL,
    created_by  varchar(64)   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(64)   NOT NULL,
    deleted_at  timestamptz   NULL,
    deleted_by  varchar(64)   NULL,
    version     bigint        NOT NULL DEFAULT 0,
    name        varchar(100)  NOT NULL,
    amount      numeric(12,2) NOT NULL
);
CREATE INDEX ix_test_record_society ON test_record (society_id);
CREATE UNIQUE INDEX ux_test_record_society_name ON test_record (society_id, name) WHERE deleted_at IS NULL;
