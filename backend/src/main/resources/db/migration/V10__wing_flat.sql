-- F-003 T-14: wings and flats (US-3, US-4). Society tables: society_id with the zero-UUID check of V2, UNIQUE (id, society_id)
-- as the target of composite foreign keys, so a row can never point to a parent of another society, even through a bug.
-- A wing and a flat are unique ignoring case among the rows that are not deleted.

CREATE TABLE wing (
    id          uuid          PRIMARY KEY,
    society_id  uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                              REFERENCES society (id),
    created_at  timestamptz   NOT NULL,
    created_by  varchar(64)   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(64)   NOT NULL,
    deleted_at  timestamptz   NULL,
    deleted_by  varchar(64)   NULL,
    version     bigint        NOT NULL DEFAULT 0,
    code        varchar(10)   NOT NULL,
    name        varchar(50)   NULL,
    CONSTRAINT ck_wing_code CHECK (code ~ '^[A-Za-z0-9]{1,10}$'),
    CONSTRAINT uq_wing_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_wing_code ON wing (society_id, lower(code)) WHERE deleted_at IS NULL;

CREATE TABLE flat (
    id                    uuid           PRIMARY KEY,
    society_id            uuid           NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                         REFERENCES society (id),
    created_at            timestamptz    NOT NULL,
    created_by            varchar(64)    NOT NULL,
    updated_at            timestamptz    NOT NULL,
    updated_by            varchar(64)    NOT NULL,
    deleted_at            timestamptz    NULL,
    deleted_by            varchar(64)    NULL,
    version               bigint         NOT NULL DEFAULT 0,
    wing_id               uuid           NOT NULL,
    number                varchar(10)    NOT NULL,
    floor                 smallint       NOT NULL,
    type                  varchar(20)    NOT NULL,
    use                   varchar(20)    NOT NULL,
    area                  numeric(7, 2)  NOT NULL,
    share_certificate_no  varchar(30)    NULL,
    owner_lives_here      boolean        NOT NULL DEFAULT true,
    CONSTRAINT fk_flat_wing FOREIGN KEY (wing_id, society_id) REFERENCES wing (id, society_id),
    CONSTRAINT ck_flat_number CHECK (number ~ '^[A-Za-z0-9][A-Za-z0-9/-]{0,9}$'),
    CONSTRAINT ck_flat_floor CHECK (floor BETWEEN -3 AND 200),
    CONSTRAINT ck_flat_type CHECK (type IN ('ONE_RK','ONE_BHK','TWO_BHK','THREE_BHK','FOUR_BHK','FIVE_BHK_PLUS','PENTHOUSE',
                                            'ROW_HOUSE','SHOP','OFFICE','OTHER')),
    CONSTRAINT ck_flat_use CHECK (use IN ('RESIDENTIAL','COMMERCIAL')),
    CONSTRAINT ck_flat_area CHECK (area > 0),
    CONSTRAINT uq_flat_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_flat_number ON flat (wing_id, lower(number)) WHERE deleted_at IS NULL;
CREATE INDEX ix_flat_society_wing ON flat (society_id, wing_id);
