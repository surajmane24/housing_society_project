-- F-005 payments, opening balances and the dues ledger (design 4.2, ADR-015). Six society tables with the standard column block
-- (ADR-005), UNIQUE (id, society_id), composite foreign keys, row-level security and grants (ADR-012), and a line each in
-- RlsInventoryIT.EXPECTED. Documents (payment, opening_balance, bill) say what happened; flat_due, flat_credit and
-- money_allocation say what is still owed and which money settled it. Nothing here is ever hard-deleted (no DELETE grant).

-- 1. One table of gapless series: bill numbers (F-004) and receipt numbers
ALTER TABLE bill_sequence ADD COLUMN series varchar(10) NOT NULL DEFAULT 'BILL';
ALTER TABLE bill_sequence ADD CONSTRAINT ck_bill_sequence_series CHECK (series IN ('BILL', 'RECEIPT'));
DROP INDEX ux_bill_sequence_year;
CREATE UNIQUE INDEX ux_bill_sequence_year ON bill_sequence (society_id, series, financial_year) WHERE deleted_at IS NULL;

-- 2. Payment: written once, then only reversed (BR-9). The society, flat and recorder texts are copies for the receipt (AC-13.2).
CREATE TABLE payment (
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
    flat_id                   uuid            NOT NULL,
    wing_id                   uuid            NOT NULL,
    flat_label                varchar(30)     NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    mode                      varchar(15)     NOT NULL,
    received_on               date            NOT NULL,
    receipt_date              date            NOT NULL,
    financial_year            varchar(7)      NOT NULL,
    number_in_year            integer         NOT NULL,
    receipt_number            varchar(20)     NOT NULL,
    reference                 varchar(35)     NULL,
    cheque_number             varchar(6)      NULL,
    cheque_date               date            NULL,
    bank_name                 varchar(60)     NULL,
    received_from             varchar(100)    NOT NULL,
    remark                    varchar(200)    NULL,
    recorded_by_member_id     uuid            NOT NULL,
    recorded_by_name          varchar(100)    NOT NULL,
    society_name              varchar(150)    NOT NULL,
    society_registration_no   varchar(50)     NULL,
    society_address           varchar(700)    NULL,
    opening_as_on             date            NULL,
    request_key               uuid            NOT NULL,
    request_hash              varchar(64)     NOT NULL,
    status                    varchar(10)     NOT NULL DEFAULT 'RECORDED',
    reversal_kind             varchar(20)     NULL,
    reversal_reason           varchar(200)    NULL,
    reversed_at               timestamptz     NULL,
    reversed_by_member_id     uuid            NULL,
    CONSTRAINT fk_payment_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_payment_wing FOREIGN KEY (wing_id, society_id) REFERENCES wing (id, society_id),
    CONSTRAINT fk_payment_recorded_by FOREIGN KEY (recorded_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_payment_reversed_by FOREIGN KEY (reversed_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_payment_amount CHECK (amount BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT ck_payment_mode CHECK (mode IN ('CASH', 'CHEQUE', 'UPI', 'BANK_TRANSFER')),
    CONSTRAINT ck_payment_mode_fields CHECK (
        (mode = 'CASH' AND amount < 200000 AND reference IS NULL AND cheque_number IS NULL AND cheque_date IS NULL AND bank_name IS NULL)
        OR (mode = 'CHEQUE' AND reference IS NULL AND cheque_number IS NOT NULL AND cheque_number ~ '^[0-9]{6}$'
            AND cheque_date IS NOT NULL AND cheque_date <= received_on AND bank_name IS NOT NULL)
        OR (mode IN ('UPI', 'BANK_TRANSFER') AND reference IS NOT NULL AND reference ~ '^[0-9A-Z]{6,35}$'
            AND cheque_number IS NULL AND cheque_date IS NULL AND bank_name IS NULL)),
    CONSTRAINT ck_payment_dates CHECK (received_on <= receipt_date),
    CONSTRAINT ck_payment_year CHECK (financial_year ~ '^[0-9]{4}-[0-9]{2}$'),
    CONSTRAINT ck_payment_number_in_year CHECK (number_in_year BETWEEN 1 AND 999999),
    CONSTRAINT ck_payment_receipt_number CHECK (receipt_number = 'R/' || financial_year || '/' || lpad(number_in_year::text, 6, '0')),
    CONSTRAINT ck_payment_status CHECK (status IN ('RECORDED', 'REVERSED')),
    CONSTRAINT ck_payment_reversal_kind CHECK (reversal_kind IS NULL OR reversal_kind IN ('PAYMENT_FAILED', 'ENTERED_BY_MISTAKE')),
    CONSTRAINT ck_payment_reversal CHECK (
        (status = 'RECORDED' AND reversal_kind IS NULL AND reversal_reason IS NULL AND reversed_at IS NULL AND reversed_by_member_id IS NULL)
        OR (status = 'REVERSED' AND reversal_kind IS NOT NULL AND reversal_reason IS NOT NULL AND reversed_at IS NOT NULL
            AND reversed_by_member_id IS NOT NULL)),
    CONSTRAINT uq_payment_id_society UNIQUE (id, society_id)
);
-- BR-11: a receipt number is used once; AC-3.7: one form is saved once
CREATE UNIQUE INDEX ux_payment_number ON payment (society_id, financial_year, number_in_year);
CREATE UNIQUE INDEX ux_payment_request ON payment (society_id, request_key);
CREATE INDEX ix_payment_flat ON payment (flat_id, received_on DESC);
CREATE INDEX ix_payment_received ON payment (society_id, received_on DESC);
CREATE INDEX ix_payment_reference ON payment (society_id, mode, reference) WHERE reference IS NOT NULL AND status = 'RECORDED';
CREATE INDEX ix_payment_cheque ON payment (society_id, cheque_number) WHERE cheque_number IS NOT NULL AND status = 'RECORDED';

-- 3. Opening balances: one "As on" date per society, at most one balance per flat (BR-15)
CREATE TABLE opening_balance_setup (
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
    as_on                     date            NOT NULL,
    CONSTRAINT uq_opening_balance_setup_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_opening_balance_setup_society ON opening_balance_setup (society_id) WHERE deleted_at IS NULL;

CREATE TABLE opening_balance (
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
    flat_id                   uuid            NOT NULL,
    kind                      varchar(10)     NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    CONSTRAINT fk_opening_balance_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_opening_balance_kind CHECK (kind IN ('DUES', 'ADVANCE')),
    CONSTRAINT ck_opening_balance_amount CHECK (amount BETWEEN 0.01 AND 9999999.99),
    CONSTRAINT uq_opening_balance_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_opening_balance_flat ON opening_balance (flat_id) WHERE deleted_at IS NULL;

-- 4. The dues ledger: what a flat owes (flat_due), money it has (flat_credit), which money settled what (money_allocation)
CREATE TABLE flat_due (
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
    flat_id                   uuid            NOT NULL,
    kind                      varchar(10)     NOT NULL,
    opening_balance_id        uuid            NULL,
    bill_id                   uuid            NULL,
    bill_number               varchar(20)     NULL,
    due_date                  date            NOT NULL,
    charges                   numeric(12, 2)  NOT NULL,
    late_fee                  numeric(12, 2)  NOT NULL DEFAULT 0,
    late_fee_waived           numeric(12, 2)  NOT NULL DEFAULT 0,
    charges_paid              numeric(12, 2)  NOT NULL DEFAULT 0,
    late_fee_paid             numeric(12, 2)  NOT NULL DEFAULT 0,
    outstanding               numeric(12, 2)  NOT NULL,
    voided_at                 timestamptz     NULL,
    CONSTRAINT fk_flat_due_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_flat_due_opening FOREIGN KEY (opening_balance_id, society_id) REFERENCES opening_balance (id, society_id),
    CONSTRAINT fk_flat_due_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT ck_flat_due_kind CHECK (
        (kind = 'OPENING' AND opening_balance_id IS NOT NULL AND bill_id IS NULL AND bill_number IS NULL AND late_fee = 0)
        OR (kind = 'BILL' AND bill_id IS NOT NULL AND bill_number IS NOT NULL AND opening_balance_id IS NULL)),
    -- the second guard behind the billing lock: no rupee more than owed can ever be allocated (AC-4.5)
    CONSTRAINT ck_flat_due_charges CHECK (charges >= 0 AND charges_paid BETWEEN 0 AND charges),
    CONSTRAINT ck_flat_due_late_fee CHECK (late_fee >= 0 AND late_fee_waived IN (0, late_fee) AND late_fee_paid BETWEEN 0 AND late_fee - late_fee_waived),
    CONSTRAINT ck_flat_due_outstanding CHECK (outstanding = charges + late_fee - late_fee_waived - charges_paid - late_fee_paid),
    CONSTRAINT ck_flat_due_voided CHECK (voided_at IS NULL OR (charges_paid = 0 AND late_fee_paid = 0)),
    CONSTRAINT uq_flat_due_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_flat_due_bill ON flat_due (bill_id) WHERE bill_id IS NOT NULL;
CREATE UNIQUE INDEX ux_flat_due_opening ON flat_due (flat_id) WHERE kind = 'OPENING' AND voided_at IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_flat_due_open ON flat_due (society_id, flat_id, due_date) WHERE voided_at IS NULL AND outstanding > 0;
CREATE INDEX ix_flat_due_flat ON flat_due (flat_id);

CREATE TABLE flat_credit (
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
    flat_id                   uuid            NOT NULL,
    kind                      varchar(10)     NOT NULL,
    opening_balance_id        uuid            NULL,
    payment_id                uuid            NULL,
    receipt_number            varchar(20)     NULL,
    received_on               date            NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    used                      numeric(12, 2)  NOT NULL DEFAULT 0,
    remaining                 numeric(12, 2)  NOT NULL,
    voided_at                 timestamptz     NULL,
    CONSTRAINT fk_flat_credit_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_flat_credit_opening FOREIGN KEY (opening_balance_id, society_id) REFERENCES opening_balance (id, society_id),
    CONSTRAINT fk_flat_credit_payment FOREIGN KEY (payment_id, society_id) REFERENCES payment (id, society_id),
    CONSTRAINT ck_flat_credit_kind CHECK (
        (kind = 'OPENING' AND opening_balance_id IS NOT NULL AND payment_id IS NULL AND receipt_number IS NULL)
        OR (kind = 'PAYMENT' AND payment_id IS NOT NULL AND receipt_number IS NOT NULL AND opening_balance_id IS NULL)),
    CONSTRAINT ck_flat_credit_amounts CHECK (amount > 0 AND used BETWEEN 0 AND amount AND remaining = amount - used),
    CONSTRAINT ck_flat_credit_voided CHECK (voided_at IS NULL OR used = 0),
    CONSTRAINT uq_flat_credit_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_flat_credit_payment ON flat_credit (payment_id) WHERE payment_id IS NOT NULL;
CREATE UNIQUE INDEX ux_flat_credit_opening ON flat_credit (flat_id) WHERE kind = 'OPENING' AND voided_at IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_flat_credit_open ON flat_credit (society_id, flat_id) WHERE voided_at IS NULL AND remaining > 0;
CREATE INDEX ix_flat_credit_flat ON flat_credit (flat_id);

-- A row is never changed and never split; it is released once, as a whole. bill_id and payment_id are copies of the due and the credit.
CREATE TABLE money_allocation (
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
    flat_id                   uuid            NOT NULL,
    credit_id                 uuid            NOT NULL,
    due_id                    uuid            NOT NULL,
    payment_id                uuid            NULL,
    bill_id                   uuid            NULL,
    part                      varchar(10)     NOT NULL,
    origin                    varchar(10)     NOT NULL,
    amount                    numeric(12, 2)  NOT NULL,
    released_at               timestamptz     NULL,
    release_reason            varchar(20)     NULL,
    CONSTRAINT fk_money_allocation_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_money_allocation_credit FOREIGN KEY (credit_id, society_id) REFERENCES flat_credit (id, society_id),
    CONSTRAINT fk_money_allocation_due FOREIGN KEY (due_id, society_id) REFERENCES flat_due (id, society_id),
    CONSTRAINT fk_money_allocation_payment FOREIGN KEY (payment_id, society_id) REFERENCES payment (id, society_id),
    CONSTRAINT fk_money_allocation_bill FOREIGN KEY (bill_id, society_id) REFERENCES bill (id, society_id),
    CONSTRAINT ck_money_allocation_part CHECK (part IN ('CHARGES', 'LATE_FEE')),
    CONSTRAINT ck_money_allocation_origin CHECK (origin IN ('PAYMENT', 'ADVANCE') AND (origin <> 'PAYMENT' OR payment_id IS NOT NULL)),
    CONSTRAINT ck_money_allocation_amount CHECK (amount > 0),
    CONSTRAINT ck_money_allocation_release CHECK ((released_at IS NULL) = (release_reason IS NULL)),
    CONSTRAINT ck_money_allocation_reason CHECK (release_reason IS NULL
        OR release_reason IN ('PAYMENT_REVERSED', 'BILL_CANCELLED', 'LATE_FEE_WAIVED', 'OPENING_CHANGED')),
    CONSTRAINT uq_money_allocation_id_society UNIQUE (id, society_id)
);
CREATE INDEX ix_money_allocation_due ON money_allocation (due_id) WHERE released_at IS NULL;
CREATE INDEX ix_money_allocation_credit ON money_allocation (credit_id);
CREATE INDEX ix_money_allocation_bill ON money_allocation (bill_id) WHERE bill_id IS NOT NULL;
CREATE INDEX ix_money_allocation_payment ON money_allocation (payment_id) WHERE payment_id IS NOT NULL;

-- 5. AC-7.8: every live bill made before F-005 is an unpaid due
INSERT INTO flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, bill_id, bill_number, due_date, charges, outstanding)
SELECT gen_random_uuid(), b.society_id, now(), 'system', now(), 'system', b.flat_id, 'BILL', b.id, b.bill_number, b.due_date, b.total, b.total
FROM bill b WHERE b.status = 'ISSUED' AND b.deleted_at IS NULL;

-- 6. Row-level security and privileges (ADR-012 rule 1)
ALTER TABLE payment ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON payment FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE opening_balance_setup ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON opening_balance_setup FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE opening_balance ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON opening_balance FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE flat_due ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON flat_due FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE flat_credit ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON flat_credit FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE money_allocation ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON money_allocation FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));

GRANT SELECT, INSERT, UPDATE ON payment, opening_balance_setup, opening_balance, flat_due, flat_credit, money_allocation TO ${approle};
