-- F-004 maintenance billing (design 4.3, ADR-013). Nine society tables. Each has the standard column block (ADR-005), the
-- zero-UUID check, UNIQUE (id, society_id) as the target of composite foreign keys, row-level security with the policy
-- society_isolation and the grants the code uses (ADR-012 rules 1 to 3), and a line in RlsInventoryIT.EXPECTED.
-- Money is numeric(12,2); a run total is numeric(14,2) (sum of up to 2,000 bills of at most 99,99,999.99).
-- Months are stored as the first day of the month (date). Nothing in this file is ever hard-deleted (no DELETE grant).

-- 1. Settings, charge heads, rates, selected flats (slice A)
CREATE TABLE billing_settings (
    id                   uuid          PRIMARY KEY,
    society_id           uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                       REFERENCES society (id),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(64)   NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(64)   NOT NULL,
    deleted_at           timestamptz   NULL,
    deleted_by           varchar(64)   NULL,
    version              bigint        NOT NULL DEFAULT 0,
    auto_billing         boolean       NOT NULL DEFAULT false,
    first_billing_month  date          NULL,
    bill_day             smallint      NOT NULL DEFAULT 1,
    due_days             smallint      NOT NULL DEFAULT 15,
    bill_note            varchar(500)  NULL,
    CONSTRAINT ck_billing_settings_first_month CHECK (first_billing_month IS NULL OR extract(day FROM first_billing_month) = 1),
    CONSTRAINT ck_billing_settings_bill_day CHECK (bill_day BETWEEN 1 AND 28),
    CONSTRAINT ck_billing_settings_due_days CHECK (due_days BETWEEN 0 AND 60),
    CONSTRAINT ck_billing_settings_auto CHECK (NOT auto_billing OR first_billing_month IS NOT NULL),
    CONSTRAINT uq_billing_settings_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_billing_settings_society ON billing_settings (society_id) WHERE deleted_at IS NULL;

CREATE TABLE charge_head (
    id             uuid          PRIMARY KEY,
    society_id     uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                 REFERENCES society (id),
    created_at     timestamptz   NOT NULL,
    created_by     varchar(64)   NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(64)   NOT NULL,
    deleted_at     timestamptz   NULL,
    deleted_by     varchar(64)   NULL,
    version        bigint        NOT NULL DEFAULT 0,
    name           varchar(60)   NOT NULL,
    description    varchar(200)  NULL,
    method         varchar(20)   NOT NULL,
    applies_to     varchar(20)   NOT NULL,
    display_order  smallint      NOT NULL,
    active         boolean       NOT NULL DEFAULT true,
    CONSTRAINT ck_charge_head_name CHECK (char_length(name) BETWEEN 2 AND 60),
    CONSTRAINT ck_charge_head_method CHECK (method IN ('FIXED_PER_FLAT', 'PER_SQFT', 'PER_UNIT')),
    CONSTRAINT ck_charge_head_applies_to CHECK (applies_to IN ('ALL_FLATS', 'RENTED_FLATS', 'SELECTED_FLATS')),
    CONSTRAINT ck_charge_head_unit_selected CHECK (method <> 'PER_UNIT' OR applies_to = 'SELECTED_FLATS'),
    CONSTRAINT ck_charge_head_order CHECK (display_order BETWEEN 1 AND 99),
    CONSTRAINT uq_charge_head_id_society UNIQUE (id, society_id)
);
-- BR-8: unique ignoring case among heads that are not deleted (active and inactive)
CREATE UNIQUE INDEX ux_charge_head_name ON charge_head (society_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE charge_rate (
    id                uuid           PRIMARY KEY,
    society_id        uuid           NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                     REFERENCES society (id),
    created_at        timestamptz    NOT NULL,
    created_by        varchar(64)    NOT NULL,
    updated_at        timestamptz    NOT NULL,
    updated_by        varchar(64)    NOT NULL,
    deleted_at        timestamptz    NULL,
    deleted_by        varchar(64)    NULL,
    version           bigint         NOT NULL DEFAULT 0,
    charge_head_id    uuid           NOT NULL,
    effective_from    date           NOT NULL,
    residential_rate  numeric(12, 2) NULL,
    commercial_rate   numeric(12, 2) NULL,
    unit_rate         numeric(12, 2) NULL,
    CONSTRAINT fk_charge_rate_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT ck_charge_rate_month CHECK (extract(day FROM effective_from) = 1),
    CONSTRAINT ck_charge_rate_kind CHECK (
        (unit_rate IS NOT NULL AND residential_rate IS NULL AND commercial_rate IS NULL)
        OR (unit_rate IS NULL AND (residential_rate IS NOT NULL OR commercial_rate IS NOT NULL))),
    -- BR-7 outer bounds; the per-method limits are checked by the service (ChargeRules)
    CONSTRAINT ck_charge_rate_range CHECK (
        (residential_rate IS NULL OR residential_rate BETWEEN 0.01 AND 1000000.00)
        AND (commercial_rate IS NULL OR commercial_rate BETWEEN 0.01 AND 1000000.00)
        AND (unit_rate IS NULL OR unit_rate BETWEEN 0.01 AND 100000.00)),
    CONSTRAINT uq_charge_rate_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_charge_rate_month ON charge_rate (charge_head_id, effective_from) WHERE deleted_at IS NULL;

CREATE TABLE charge_head_flat (
    id              uuid          PRIMARY KEY,
    society_id      uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                  REFERENCES society (id),
    created_at      timestamptz   NOT NULL,
    created_by      varchar(64)   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(64)   NOT NULL,
    deleted_at      timestamptz   NULL,
    deleted_by      varchar(64)   NULL,
    version         bigint        NOT NULL DEFAULT 0,
    charge_head_id  uuid          NOT NULL,
    flat_id         uuid          NOT NULL,
    units           smallint      NULL,
    CONSTRAINT fk_charge_head_flat_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT fk_charge_head_flat_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_charge_head_flat_units CHECK (units IS NULL OR units BETWEEN 1 AND 99),
    CONSTRAINT uq_charge_head_flat_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_charge_head_flat ON charge_head_flat (charge_head_id, flat_id) WHERE deleted_at IS NULL;

-- 2. Runs, bills, lines, numbers (slice B)
CREATE TABLE bill_run (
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
    billing_month         date           NOT NULL,
    trigger_kind          varchar(10)    NOT NULL,
    started_by_member_id  uuid           NULL,
    started_at            timestamptz    NOT NULL,
    finished_at           timestamptz    NOT NULL,
    status                varchar(10)    NOT NULL,
    failure_code          varchar(40)    NULL,
    failure_flat_label    varchar(30)    NULL,
    bills_made            integer        NOT NULL DEFAULT 0,
    flats_skipped         integer        NOT NULL DEFAULT 0,
    flats_already_billed  integer        NOT NULL DEFAULT 0,
    total                 numeric(14, 2) NOT NULL DEFAULT 0,
    CONSTRAINT fk_bill_run_member FOREIGN KEY (started_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_bill_run_month CHECK (extract(day FROM billing_month) = 1),
    CONSTRAINT ck_bill_run_trigger CHECK (trigger_kind IN ('MANUAL', 'SYSTEM')),
    CONSTRAINT ck_bill_run_by CHECK ((trigger_kind = 'MANUAL') = (started_by_member_id IS NOT NULL)),
    CONSTRAINT ck_bill_run_status CHECK (status IN ('DONE', 'FAILED')),
    CONSTRAINT ck_bill_run_failure CHECK ((status = 'FAILED') = (failure_code IS NOT NULL)),
    CONSTRAINT ck_bill_run_failed_empty CHECK (status = 'DONE' OR (bills_made = 0 AND total = 0)),
    CONSTRAINT ck_bill_run_counts CHECK (bills_made >= 0 AND flats_skipped >= 0 AND flats_already_billed >= 0 AND total >= 0),
    CONSTRAINT ck_bill_run_times CHECK (finished_at >= started_at),
    CONSTRAINT uq_bill_run_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_bill_run_society_month ON bill_run (society_id, billing_month DESC, started_at DESC);

CREATE TABLE bill_run_skip (
    id           uuid          PRIMARY KEY,
    society_id   uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                               REFERENCES society (id),
    created_at   timestamptz   NOT NULL,
    created_by   varchar(64)   NOT NULL,
    updated_at   timestamptz   NOT NULL,
    updated_by   varchar(64)   NOT NULL,
    deleted_at   timestamptz   NULL,
    deleted_by   varchar(64)   NULL,
    version      bigint        NOT NULL DEFAULT 0,
    bill_run_id  uuid          NOT NULL,
    flat_id      uuid          NOT NULL,
    flat_label   varchar(30)   NOT NULL,
    reason       varchar(30)   NOT NULL,
    CONSTRAINT fk_bill_run_skip_run FOREIGN KEY (bill_run_id, society_id) REFERENCES bill_run (id, society_id),
    CONSTRAINT fk_bill_run_skip_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_bill_run_skip_reason CHECK (reason IN ('NOTHING_TO_CHARGE')),
    CONSTRAINT uq_bill_run_skip_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_bill_run_skip_run ON bill_run_skip (bill_run_id);

CREATE TABLE bill_sequence (
    id              uuid          PRIMARY KEY,
    society_id      uuid          NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                  REFERENCES society (id),
    created_at      timestamptz   NOT NULL,
    created_by      varchar(64)   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    updated_by      varchar(64)   NOT NULL,
    deleted_at      timestamptz   NULL,
    deleted_by      varchar(64)   NULL,
    version         bigint        NOT NULL DEFAULT 0,
    financial_year  varchar(7)    NOT NULL,
    last_number     integer       NOT NULL DEFAULT 0,
    CONSTRAINT ck_bill_sequence_year CHECK (financial_year ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_bill_sequence_last CHECK (last_number BETWEEN 0 AND 999999),
    CONSTRAINT uq_bill_sequence_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bill_sequence_year ON bill_sequence (society_id, financial_year) WHERE deleted_at IS NULL;

CREATE TABLE bill (
    id                      uuid            PRIMARY KEY,
    society_id              uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                            REFERENCES society (id),
    created_at              timestamptz     NOT NULL,
    created_by              varchar(64)     NOT NULL,
    updated_at              timestamptz     NOT NULL,
    updated_by              varchar(64)     NOT NULL,
    deleted_at              timestamptz     NULL,
    deleted_by              varchar(64)     NULL,
    version                 bigint          NOT NULL DEFAULT 0,
    bill_run_id             uuid            NOT NULL,
    kind                    varchar(20)     NOT NULL DEFAULT 'MONTHLY',
    flat_id                 uuid            NOT NULL,
    wing_id                 uuid            NOT NULL,
    flat_label              varchar(30)     NOT NULL,
    flat_use                varchar(20)     NOT NULL,
    area                    numeric(7, 2)   NOT NULL,
    area_basis              varchar(20)     NOT NULL,
    billing_month           date            NOT NULL,
    financial_year          varchar(7)      NOT NULL,
    number_in_year          integer         NOT NULL,
    bill_number             varchar(20)     NOT NULL,
    bill_date               date            NOT NULL,
    due_date                date            NOT NULL,
    billed_to               varchar(100)[]  NOT NULL,
    total                   numeric(12, 2)  NOT NULL,
    note                    varchar(500)    NULL,
    status                  varchar(10)     NOT NULL DEFAULT 'ISSUED',
    cancel_reason           varchar(200)    NULL,
    cancelled_at            timestamptz     NULL,
    cancelled_by_member_id  uuid            NULL,
    CONSTRAINT fk_bill_run FOREIGN KEY (bill_run_id, society_id) REFERENCES bill_run (id, society_id),
    CONSTRAINT fk_bill_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_bill_wing FOREIGN KEY (wing_id, society_id) REFERENCES wing (id, society_id),
    CONSTRAINT fk_bill_cancelled_by FOREIGN KEY (cancelled_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_bill_kind CHECK (kind IN ('MONTHLY')),
    CONSTRAINT ck_bill_use CHECK (flat_use IN ('RESIDENTIAL', 'COMMERCIAL')),
    CONSTRAINT ck_bill_area CHECK (area > 0),
    CONSTRAINT ck_bill_area_basis CHECK (area_basis IN ('CARPET', 'BUILT_UP', 'SUPER_BUILT_UP')),
    CONSTRAINT ck_bill_month CHECK (extract(day FROM billing_month) = 1),
    CONSTRAINT ck_bill_year CHECK (financial_year ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_bill_number_in_year CHECK (number_in_year BETWEEN 1 AND 999999),
    CONSTRAINT ck_bill_number CHECK (bill_number = financial_year || '/' || lpad(number_in_year::text, 6, '0')),
    CONSTRAINT ck_bill_due CHECK (due_date >= bill_date AND due_date <= bill_date + 60),
    CONSTRAINT ck_bill_total CHECK (total BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT ck_bill_status CHECK (status IN ('ISSUED', 'CANCELLED')),
    CONSTRAINT ck_bill_cancel CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL)),
    CONSTRAINT uq_bill_id_society UNIQUE (id, society_id)
);
-- BR-12: a number is used once per society and financial year (cancelled bills keep theirs; bills are never deleted)
CREATE UNIQUE INDEX ux_bill_number ON bill (society_id, financial_year, number_in_year);
-- BR-3: at most one live monthly bill per flat and month (the second guard behind the billing lock)
CREATE UNIQUE INDEX ux_bill_live_month ON bill (flat_id, billing_month)
    WHERE kind = 'MONTHLY' AND status = 'ISSUED' AND deleted_at IS NULL;
CREATE INDEX ix_bill_society_month ON bill (society_id, billing_month DESC, number_in_year DESC);
CREATE INDEX ix_bill_flat_month ON bill (flat_id, billing_month DESC);
CREATE INDEX ix_bill_run ON bill (bill_run_id);

CREATE TABLE bill_line (
    id              uuid            PRIMARY KEY,
    society_id      uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                    REFERENCES society (id),
    created_at      timestamptz     NOT NULL,
    created_by      varchar(64)     NOT NULL,
    updated_at      timestamptz     NOT NULL,
    updated_by      varchar(64)     NOT NULL,
    deleted_at      timestamptz     NULL,
    deleted_by      varchar(64)     NULL,
    version         bigint          NOT NULL DEFAULT 0,
    bill_id         uuid            NOT NULL,
    line_no         smallint        NOT NULL,
    source          varchar(20)     NOT NULL,
    charge_head_id  uuid            NULL,
    head_name       varchar(60)     NOT NULL,
    method          varchar(20)     NOT NULL,
    rate            numeric(12, 2)  NOT NULL,
    quantity        numeric(9, 2)   NOT NULL,
    amount          numeric(12, 2)  NOT NULL,
    CONSTRAINT fk_bill_line_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT fk_bill_line_head FOREIGN KEY (charge_head_id, society_id) REFERENCES charge_head (id, society_id),
    CONSTRAINT ck_bill_line_source CHECK (source IN ('CHARGE_HEAD')),
    CONSTRAINT ck_bill_line_head CHECK (source <> 'CHARGE_HEAD' OR charge_head_id IS NOT NULL),
    CONSTRAINT ck_bill_line_method CHECK (method IN ('FIXED_PER_FLAT', 'PER_SQFT', 'PER_UNIT')),
    CONSTRAINT ck_bill_line_no CHECK (line_no BETWEEN 1 AND 99),
    CONSTRAINT ck_bill_line_values CHECK (rate > 0 AND quantity > 0 AND amount BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT uq_bill_line_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bill_line_no ON bill_line (bill_id, line_no);
CREATE INDEX ix_bill_line_head ON bill_line (charge_head_id) WHERE charge_head_id IS NOT NULL;

-- 3. Row-level security and privileges (ADR-012 rule 1; RlsInventoryIT.EXPECTED gets the nine lines, kind S, "SIU")
ALTER TABLE billing_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON billing_settings FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_head ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_head FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_rate ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_rate FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE charge_head_flat ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON charge_head_flat FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_run ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_run FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_run_skip ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_run_skip FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_sequence ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_sequence FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bill_line ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_line FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON billing_settings, charge_head, charge_rate, charge_head_flat, bill_run, bill_run_skip,
    bill_sequence, bill, bill_line TO ${approle};

-- 4. X-9: the societies whose automatic billing is On (AC-14.3, D-1). Only the ids. Called only by BillingSocietyStore.
CREATE FUNCTION hsp_rls.societies_with_auto_billing() RETURNS SETOF uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT b.society_id
    FROM public.billing_settings b
    JOIN public.society s ON s.id = b.society_id
    WHERE b.auto_billing AND b.deleted_at IS NULL AND s.deleted_at IS NULL
    ORDER BY b.society_id
$$;
REVOKE ALL ON FUNCTION hsp_rls.societies_with_auto_billing() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.societies_with_auto_billing() TO ${approle};
