-- F-005 late fee (design 4.3, ADR-013 amended, ADR-015). The rule is copied to each bill when it is made and never changes; the waiver
-- is its own row, so a bill stays as it was made (BR-12, BR-13). Two society tables, each with a line in RlsInventoryIT.EXPECTED.

-- 1. Settings: Off until the society switches it on (AC-10.1)
ALTER TABLE billing_settings
    ADD COLUMN late_fee_method     varchar(20)     NOT NULL DEFAULT 'OFF',
    ADD COLUMN late_fee_rate       numeric(4, 2)   NULL,
    ADD COLUMN late_fee_amount     numeric(12, 2)  NULL,
    ADD COLUMN late_fee_grace_days smallint        NULL;
ALTER TABLE billing_settings ADD CONSTRAINT ck_billing_settings_late_fee CHECK (
    (late_fee_method = 'OFF' AND late_fee_rate IS NULL AND late_fee_amount IS NULL AND late_fee_grace_days IS NULL)
    OR (late_fee_method = 'SIMPLE_INTEREST' AND late_fee_rate IS NOT NULL AND late_fee_rate BETWEEN 0.01 AND 21.00 AND late_fee_amount IS NULL
        AND late_fee_grace_days IS NOT NULL AND late_fee_grace_days BETWEEN 0 AND 30)
    OR (late_fee_method = 'FIXED_AMOUNT' AND late_fee_amount IS NOT NULL AND late_fee_amount BETWEEN 1.00 AND 5000.00 AND late_fee_rate IS NULL
        AND late_fee_grace_days IS NOT NULL AND late_fee_grace_days BETWEEN 0 AND 30));

-- 2. Bill: the rule in force when it was made (NULL = no late fee: Off, or made before F-005) and the late-fee part of its total
ALTER TABLE bill
    ADD COLUMN late_fee_method     varchar(20)     NULL,
    ADD COLUMN late_fee_rate       numeric(4, 2)   NULL,
    ADD COLUMN late_fee_amount     numeric(12, 2)  NULL,
    ADD COLUMN late_fee_grace_days smallint        NULL,
    ADD COLUMN late_fee_total      numeric(12, 2)  NOT NULL DEFAULT 0;
ALTER TABLE bill ADD CONSTRAINT ck_bill_late_fee_rule CHECK (
    (late_fee_method IS NULL AND late_fee_rate IS NULL AND late_fee_amount IS NULL AND late_fee_grace_days IS NULL)
    OR (late_fee_method IS NOT NULL AND late_fee_method = 'SIMPLE_INTEREST' AND late_fee_rate IS NOT NULL AND late_fee_rate BETWEEN 0.01 AND 21.00
        AND late_fee_amount IS NULL AND late_fee_grace_days IS NOT NULL AND late_fee_grace_days BETWEEN 0 AND 30)
    OR (late_fee_method IS NOT NULL AND late_fee_method = 'FIXED_AMOUNT' AND late_fee_amount IS NOT NULL AND late_fee_amount BETWEEN 1.00 AND 5000.00
        AND late_fee_rate IS NULL AND late_fee_grace_days IS NOT NULL AND late_fee_grace_days BETWEEN 0 AND 30));
ALTER TABLE bill ADD CONSTRAINT ck_bill_late_fee_total CHECK (late_fee_total BETWEEN 0 AND total);

-- 3. Bill line: a PENALTY line has no head, method, rate or quantity; its basis is in bill_late_fee
ALTER TABLE bill_line DROP CONSTRAINT ck_bill_line_source;
ALTER TABLE bill_line DROP CONSTRAINT ck_bill_line_head;
ALTER TABLE bill_line ALTER COLUMN method DROP NOT NULL;
ALTER TABLE bill_line ALTER COLUMN rate DROP NOT NULL;
ALTER TABLE bill_line ALTER COLUMN quantity DROP NOT NULL;
ALTER TABLE bill_line ADD CONSTRAINT ck_bill_line_source CHECK (source IN ('CHARGE_HEAD', 'PENALTY'));
ALTER TABLE bill_line ADD CONSTRAINT ck_bill_line_basis CHECK (
    (source = 'CHARGE_HEAD' AND charge_head_id IS NOT NULL AND method IS NOT NULL AND rate IS NOT NULL AND quantity IS NOT NULL)
    OR (source = 'PENALTY' AND charge_head_id IS NULL AND method IS NULL AND rate IS NULL AND quantity IS NULL));
CREATE UNIQUE INDEX ux_bill_line_penalty ON bill_line (bill_id) WHERE source = 'PENALTY';

-- 4. The breakdown of a late-fee line: one row per late bill (AC-11.1)
CREATE TABLE bill_late_fee (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    bill_id                   uuid            NOT NULL,
    late_bill_id              uuid            NOT NULL,
    late_bill_number          varchar(20)     NOT NULL,
    days                      integer         NOT NULL,
    counted_to                date            NOT NULL,
    due_so_far                numeric(12, 2)  NOT NULL,
    already_charged           numeric(12, 2)  NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    CONSTRAINT fk_bill_late_fee_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT fk_bill_late_fee_late_bill FOREIGN KEY (late_bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT ck_bill_late_fee_bills CHECK (bill_id <> late_bill_id),
    CONSTRAINT ck_bill_late_fee_days CHECK (days >= 0),
    CONSTRAINT ck_bill_late_fee_amounts CHECK (amount > 0 AND already_charged >= 0 AND amount = due_so_far - already_charged),
    CONSTRAINT uq_bill_late_fee_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bill_late_fee ON bill_late_fee (bill_id, late_bill_id);
CREATE INDEX ix_bill_late_fee_late_bill ON bill_late_fee (late_bill_id);

-- 5. The waiver: the whole late fee of one bill, once, with a reason (BR-13)
CREATE TABLE late_fee_waiver (
    id                        uuid            PRIMARY KEY,
    society_id                uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                              REFERENCES society (id),
    created_at                timestamptz     NOT NULL,
    created_by                varchar(64)     NOT NULL,
    updated_at                timestamptz     NOT NULL,
    updated_by                varchar(64)     NOT NULL,
    deleted_at                timestamptz     NULL,
    deleted_by                varchar(64)     NULL,
    version                   bigint          NOT NULL DEFAULT 0,
    bill_id                   uuid            NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    reason                    varchar(200)    NOT NULL,
    waived_at                 timestamptz     NOT NULL,
    waived_by_member_id       uuid            NOT NULL,
    CONSTRAINT fk_late_fee_waiver_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT fk_late_fee_waiver_member FOREIGN KEY (waived_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_late_fee_waiver_amount CHECK (amount > 0),
    CONSTRAINT uq_late_fee_waiver_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_late_fee_waiver_bill ON late_fee_waiver (bill_id);

-- 6. Row-level security and privileges (ADR-012 rule 1)
ALTER TABLE bill_late_fee ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bill_late_fee FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE late_fee_waiver ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON late_fee_waiver FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON bill_late_fee, late_fee_waiver TO ${approle};
