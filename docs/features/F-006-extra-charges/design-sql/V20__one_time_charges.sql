-- F-006 one-time charges (design 4, ADR-013 amended 2026-12-23). One new society table (one_time_charge) with row-level security,
-- policy and grants here and a line in RlsInventoryIT.EXPECTED. A one-time bill is a bill of kind ONE_TIME with exactly one line of
-- source ONE_TIME_CHARGE: it has NO bill run and NO billing month, so it can never lock the first billing month, shift a rate month or
-- look like a run of a month (AC-8.7). Nothing in V15 to V17 is edited; the CHECKs are replaced here.

-- 1. The charge: what was decided once. Never changed after it is issued; only the three "whole charge cancelled" columns are set later.
CREATE TABLE one_time_charge (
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
    title                   varchar(60)     NOT NULL,
    category                varchar(20)     NOT NULL,
    description             varchar(200)    NULL,
    method                  varchar(20)     NOT NULL,
    rate                    numeric(12, 2)  NOT NULL,
    applies_to              varchar(20)     NOT NULL,
    charge_date             date            NOT NULL,
    due_date                date            NOT NULL,
    flat_count              integer         NOT NULL,
    total                   numeric(14, 2)  NOT NULL,
    issued_at               timestamptz     NOT NULL,
    issued_by_member_id     uuid            NOT NULL,
    request_key             uuid            NOT NULL,
    request_hash            varchar(64)     NOT NULL,
    cancel_reason           varchar(200)    NULL,
    cancelled_at            timestamptz     NULL,
    cancelled_by_member_id  uuid            NULL,
    CONSTRAINT fk_one_time_charge_issued_by FOREIGN KEY (issued_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_one_time_charge_cancelled_by FOREIGN KEY (cancelled_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_one_time_charge_title CHECK (char_length(title) BETWEEN 3 AND 60),
    CONSTRAINT ck_one_time_charge_category CHECK (category IN ('REPAIRS', 'EVENT', 'FINE', 'OTHER')),
    CONSTRAINT ck_one_time_charge_method CHECK (method IN ('FIXED_PER_FLAT', 'PER_SQFT')),
    -- BR-5: amount per flat 0.01 to 99,99,999.99; rate per sq.ft 0.01 to 1,000.00
    CONSTRAINT ck_one_time_charge_rate CHECK (
        (method = 'FIXED_PER_FLAT' AND rate BETWEEN 0.01 AND 9999999.99)
        OR (method = 'PER_SQFT' AND rate BETWEEN 0.01 AND 1000.00)),
    CONSTRAINT ck_one_time_charge_applies_to CHECK (applies_to IN ('ALL_FLATS', 'SELECTED_FLATS')),
    CONSTRAINT ck_one_time_charge_due CHECK (due_date >= charge_date AND due_date <= charge_date + 60),
    CONSTRAINT ck_one_time_charge_counts CHECK (flat_count >= 1 AND total >= 0.01),
    CONSTRAINT ck_one_time_charge_hash CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_one_time_charge_cancel CHECK (
        (cancelled_at IS NULL AND cancel_reason IS NULL AND cancelled_by_member_id IS NULL)
        OR (cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL AND cancelled_by_member_id IS NOT NULL)),
    CONSTRAINT uq_one_time_charge_id_society UNIQUE (id, society_id)
);
-- AC-2.4: the same form sent twice gives one charge (the second guard behind the billing lock; charges are never deleted)
CREATE UNIQUE INDEX ux_one_time_charge_request ON one_time_charge (society_id, request_key);
CREATE INDEX ix_one_time_charge_society_date ON one_time_charge (society_id, charge_date DESC, issued_at DESC);

-- 2. Bill: kind ONE_TIME. It points to its charge and copies title, category and description (a bill stays readable by itself).
ALTER TABLE bill ALTER COLUMN bill_run_id DROP NOT NULL;
ALTER TABLE bill ALTER COLUMN billing_month DROP NOT NULL;
ALTER TABLE bill
    ADD COLUMN one_time_charge_id  uuid          NULL,
    ADD COLUMN title               varchar(60)   NULL,
    ADD COLUMN charge_category     varchar(20)   NULL,
    ADD COLUMN description         varchar(200)  NULL;
ALTER TABLE bill ADD CONSTRAINT fk_bill_one_time_charge FOREIGN KEY (one_time_charge_id, society_id) REFERENCES one_time_charge (id, society_id);
ALTER TABLE bill DROP CONSTRAINT ck_bill_kind;
ALTER TABLE bill ADD CONSTRAINT ck_bill_kind CHECK (kind IN ('MONTHLY', 'ONE_TIME'));
-- A monthly bill has a run and a month and nothing of a charge; a one-time bill has a charge, a title and a category, no run, no month
-- and never a late-fee part (AC-3.6).
ALTER TABLE bill ADD CONSTRAINT ck_bill_kind_shape CHECK (
    (kind = 'MONTHLY' AND bill_run_id IS NOT NULL AND billing_month IS NOT NULL AND one_time_charge_id IS NULL
        AND title IS NULL AND charge_category IS NULL AND description IS NULL)
    OR (kind = 'ONE_TIME' AND bill_run_id IS NULL AND billing_month IS NULL AND one_time_charge_id IS NOT NULL
        AND title IS NOT NULL AND charge_category IS NOT NULL AND late_fee_total = 0));
ALTER TABLE bill ADD CONSTRAINT ck_bill_title CHECK (title IS NULL OR char_length(title) BETWEEN 3 AND 60);
ALTER TABLE bill ADD CONSTRAINT ck_bill_charge_category CHECK (charge_category IS NULL OR charge_category IN ('REPAIRS', 'EVENT', 'FINE', 'OTHER'));
-- A charge bills a flat once (cancelled bills count: a charge is never issued again, AC-5.5)
CREATE UNIQUE INDEX ux_bill_charge_flat ON bill (one_time_charge_id, flat_id) WHERE one_time_charge_id IS NOT NULL;
-- The lists are newest first by bill date for both kinds (design 3.4)
CREATE INDEX ix_bill_society_date ON bill (society_id, bill_date DESC);

-- 3. Bill line: source ONE_TIME_CHARGE has no head; method is Fixed per flat or Per sq.ft with its rate and quantity.
--    PENALTY stays the late-fee line of F-005; a fine of F-006 is a ONE_TIME_CHARGE line.
ALTER TABLE bill_line DROP CONSTRAINT ck_bill_line_source;
ALTER TABLE bill_line DROP CONSTRAINT ck_bill_line_basis;
ALTER TABLE bill_line ADD CONSTRAINT ck_bill_line_source CHECK (source IN ('CHARGE_HEAD', 'PENALTY', 'ONE_TIME_CHARGE'));
ALTER TABLE bill_line ADD CONSTRAINT ck_bill_line_basis CHECK (
    (source = 'CHARGE_HEAD' AND charge_head_id IS NOT NULL AND method IS NOT NULL AND rate IS NOT NULL AND quantity IS NOT NULL)
    OR (source = 'PENALTY' AND charge_head_id IS NULL AND method IS NULL AND rate IS NULL AND quantity IS NULL)
    OR (source = 'ONE_TIME_CHARGE' AND charge_head_id IS NULL AND method IS NOT NULL AND method IN ('FIXED_PER_FLAT', 'PER_SQFT')
        AND rate IS NOT NULL AND quantity IS NOT NULL));
CREATE UNIQUE INDEX ux_bill_line_one_time ON bill_line (bill_id) WHERE source = 'ONE_TIME_CHARGE';

-- 4. Row-level security and privileges (ADR-012 rule 1). No DELETE grant: nothing here is ever hard-deleted.
ALTER TABLE one_time_charge ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON one_time_charge FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON one_time_charge TO ${approle};
