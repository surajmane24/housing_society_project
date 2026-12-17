-- F-003 T-19: tenancies and flat links (US-5 to US-8, BR-4, BR-5). Society tables like wing and flat (V10): society_id with the
-- zero-UUID check, UNIQUE (id, society_id) and composite foreign keys, so a row can never point to a parent of another society.
-- Also the one change to the F-002 table society_member (ADR-009, design 4.3): nothing is removed and every F-002 row keeps its roles.

-- F-002 CHANGE 1: the target of the composite keys
ALTER TABLE society_member ADD CONSTRAINT uq_member_id_society UNIQUE (id, society_id);

-- F-002 CHANGE 2: false for every F-002 person, so the roles of the F-002 invite stay exactly as they are until an admin links him
-- (AC-10.4). The link code sets it to true on the first link; "Not linked to a flat" = a resident role and false (AC-10.5).
ALTER TABLE society_member ADD COLUMN roles_follow_links boolean NOT NULL DEFAULT false;

-- F-002 CHANGE 3: BR-11 ends access by removing the last resident role, so an empty role list is allowed for DEACTIVATED only.
ALTER TABLE society_member DROP CONSTRAINT ck_member_roles;
ALTER TABLE society_member ADD CONSTRAINT ck_member_roles CHECK (
    (cardinality(roles) >= 1 OR status = 'DEACTIVATED')
    AND roles <@ ARRAY['SOCIETY_ADMIN','TREASURER','COMMITTEE_MEMBER','OWNER','TENANT','FAMILY_MEMBER']::varchar[]);

CREATE TABLE tenancy (
    id                  uuid          PRIMARY KEY,
    society_id          uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                      REFERENCES society (id),
    created_at          timestamptz   NOT NULL,
    created_by          varchar(64)   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    updated_by          varchar(64)   NOT NULL,
    deleted_at          timestamptz   NULL,
    deleted_by          varchar(64)   NULL,
    version             bigint        NOT NULL DEFAULT 0,
    flat_id             uuid          NOT NULL,
    moved_in_on         date          NOT NULL,
    moved_out_on        date          NULL,
    agreement_start     date          NULL,
    agreement_end       date          NULL,
    police_verification varchar(20)   NOT NULL DEFAULT 'NOT_RECORDED',
    police_verified_on  date          NULL,
    CONSTRAINT fk_tenancy_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT uq_tenancy_id_society UNIQUE (id, society_id),
    CONSTRAINT uq_tenancy_id_flat_society UNIQUE (id, flat_id, society_id),
    CONSTRAINT ck_tenancy_moved_in CHECK (moved_in_on >= DATE '1950-01-01'),
    CONSTRAINT ck_tenancy_moved_out CHECK (moved_out_on IS NULL OR moved_out_on >= moved_in_on),
    CONSTRAINT ck_tenancy_agreement CHECK (agreement_start IS NULL OR agreement_end IS NULL OR agreement_end > agreement_start),
    CONSTRAINT ck_tenancy_police CHECK (police_verification IN ('NOT_RECORDED','PENDING','DONE')),
    CONSTRAINT ck_tenancy_police_date CHECK (police_verified_on IS NULL OR police_verification = 'DONE')
);
-- BR-4: one current tenancy per flat
CREATE UNIQUE INDEX ux_tenancy_current ON tenancy (flat_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_tenancy_flat ON tenancy (flat_id, moved_out_on);

CREATE TABLE flat_link (
    id                  uuid          PRIMARY KEY,
    society_id          uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                      REFERENCES society (id),
    created_at          timestamptz   NOT NULL,
    created_by          varchar(64)   NOT NULL,
    updated_at          timestamptz   NOT NULL,
    updated_by          varchar(64)   NOT NULL,
    deleted_at          timestamptz   NULL,
    deleted_by          varchar(64)   NULL,
    version             bigint        NOT NULL DEFAULT 0,
    flat_id             uuid          NOT NULL,
    member_id           uuid          NOT NULL,
    tenancy_id          uuid          NULL,
    relation            varchar(10)   NOT NULL,
    household           varchar(10)   NOT NULL,
    family_relation     varchar(20)   NULL,
    is_primary          boolean       NOT NULL DEFAULT false,
    moved_in_on         date          NULL,
    moved_out_on        date          NULL,
    end_reason          varchar(20)   NULL,
    added_by_member_id  uuid          NULL,
    CONSTRAINT fk_link_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_link_member FOREIGN KEY (member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_link_tenancy FOREIGN KEY (tenancy_id, flat_id, society_id) REFERENCES tenancy (id, flat_id, society_id),
    CONSTRAINT fk_link_added_by FOREIGN KEY (added_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_link_relation CHECK (relation IN ('OWNER','TENANT','FAMILY')),
    CONSTRAINT ck_link_household CHECK (household IN ('OWNER','TENANT')),
    CONSTRAINT ck_link_relation_household CHECK (relation = 'FAMILY' OR relation = household),
    CONSTRAINT ck_link_family_relation CHECK ((relation = 'FAMILY') = (family_relation IS NOT NULL)),
    CONSTRAINT ck_link_family_list CHECK (family_relation IS NULL OR family_relation IN
        ('SPOUSE','SON','DAUGHTER','FATHER','MOTHER','BROTHER','SISTER','OTHER_RELATIVE')),
    CONSTRAINT ck_link_tenancy CHECK ((household = 'TENANT') = (tenancy_id IS NOT NULL)),
    CONSTRAINT ck_link_primary CHECK (NOT (is_primary AND relation = 'FAMILY')),
    CONSTRAINT ck_link_moved_in CHECK (moved_in_on IS NULL OR moved_in_on >= DATE '1950-01-01'),
    CONSTRAINT ck_link_moved_out CHECK (moved_out_on IS NULL OR moved_in_on IS NULL OR moved_out_on >= moved_in_on),
    CONSTRAINT ck_link_end_reason CHECK ((moved_out_on IS NULL) = (end_reason IS NULL)),
    CONSTRAINT ck_link_end_reason_list CHECK (end_reason IS NULL OR end_reason IN ('MOVED_OUT','TRANSFER','LEFT'))
);
-- BR-5: a person has one current link per flat
CREATE UNIQUE INDEX ux_flat_link_current ON flat_link (flat_id, member_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL;
-- BR-4: one primary per household
CREATE UNIQUE INDEX ux_flat_link_primary ON flat_link (flat_id, household) WHERE is_primary AND moved_out_on IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_flat_link_member ON flat_link (society_id, member_id) WHERE moved_out_on IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_flat_link_flat ON flat_link (flat_id, moved_out_on);
