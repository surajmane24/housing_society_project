-- F-002 T-3: society, person (platform-level) and society_member (society table).
-- "Std" = the standard column block of V1 (id, audit columns, soft delete, version).

CREATE TABLE society (
    id          uuid          PRIMARY KEY,
    created_at  timestamptz   NOT NULL,
    created_by  varchar(64)   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(64)   NOT NULL,
    deleted_at  timestamptz   NULL,
    deleted_by  varchar(64)   NULL,
    version     bigint        NOT NULL DEFAULT 0,
    name        varchar(150)  NOT NULL
);

-- One person per mobile number (BR-4). Platform-level: the number is unique over all societies.
CREATE TABLE person (
    id          uuid          PRIMARY KEY,
    created_at  timestamptz   NOT NULL,
    created_by  varchar(64)   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(64)   NOT NULL,
    deleted_at  timestamptz   NULL,
    deleted_by  varchar(64)   NULL,
    version     bigint        NOT NULL DEFAULT 0,
    name        varchar(100)  NOT NULL,
    mobile      varchar(16)   NOT NULL,
    email       varchar(254)  NULL,
    language    varchar(5)    NOT NULL DEFAULT 'en'
);
CREATE UNIQUE INDEX ux_person_mobile ON person (mobile) WHERE deleted_at IS NULL;

-- One membership per society, with roles. Today one membership per person: the unique index below is the only thing
-- to drop when a person may belong to several societies (Q4).
CREATE TABLE society_member (
    id                uuid          PRIMARY KEY,
    society_id        uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                    REFERENCES society (id),
    created_at        timestamptz   NOT NULL,
    created_by        varchar(64)   NOT NULL,
    updated_at        timestamptz   NOT NULL,
    updated_by        varchar(64)   NOT NULL,
    deleted_at        timestamptz   NULL,
    deleted_by        varchar(64)   NULL,
    version           bigint        NOT NULL DEFAULT 0,
    person_id         uuid          NOT NULL REFERENCES person (id),
    roles             varchar(32)[] NOT NULL,
    flat_label        varchar(30)   NULL,
    status            varchar(20)   NOT NULL,
    invited_by        uuid          NULL REFERENCES person (id),  -- null = the operator's set-up
    invited_at        timestamptz   NOT NULL,
    invite_expires_at timestamptz   NULL,
    activated_at      timestamptz   NULL,
    first_login_at    timestamptz   NULL,
    last_login_at     timestamptz   NULL,
    CONSTRAINT ck_member_roles CHECK (
        cardinality(roles) >= 1
        AND roles <@ ARRAY['SOCIETY_ADMIN','TREASURER','COMMITTEE_MEMBER','OWNER','TENANT','FAMILY_MEMBER']::varchar[]),
    CONSTRAINT ck_member_status CHECK (status IN ('INVITED','ACTIVE','DEACTIVATED'))
);
CREATE UNIQUE INDEX ux_member_person ON society_member (person_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_member_society_status ON society_member (society_id, status);
