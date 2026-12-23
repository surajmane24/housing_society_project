-- F-007 slices B and C (design 4.2, 4.3). Two society tables (expense, expense_settings) with row-level security, policy and grants
-- here and two lines in RlsInventoryIT.EXPECTED. An expense is the society's, never a flat's (BR-1). Bill files are rows of
-- stored_file (V21) with owner_type 'EXPENSE' and owner_id = expense.id; the expense holds no file column. There is no stored monthly
-- figure: every total is a sum over this table (AC-7.8).

CREATE TABLE expense (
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
    expense_date            date            NOT NULL,
    category                varchar(30)     NOT NULL,
    vendor                  varchar(100)    NOT NULL,
    amount                  numeric(12, 2)  NOT NULL,
    description             varchar(200)    NULL,
    bill_number             varchar(30)     NULL,
    payment_mode            varchar(20)     NULL,
    payment_reference       varchar(35)     NULL,
    status                  varchar(20)     NOT NULL,
    entered_by_member_id    uuid            NOT NULL,
    entered_at              timestamptz     NOT NULL,
    changed_by_member_id    uuid            NULL,
    changed_at              timestamptz     NULL,
    -- the Sender (BR-4): whose save put the expense into WAITING_APPROVAL the last time
    sender_member_id        uuid            NULL,
    sent_at                 timestamptz     NULL,
    -- how often it was sent for approval; part of the notification keys (AC-8.1, AC-8.4)
    submission_no           integer         NOT NULL DEFAULT 0,
    approved_by_member_id   uuid            NULL,
    approved_at             timestamptz     NULL,
    -- the newest rejection; it stays when the Sender sends the expense again (AC-4.3)
    rejected_by_member_id   uuid            NULL,
    rejected_at             timestamptz     NULL,
    reject_reason           varchar(200)    NULL,
    cancelled_by_member_id  uuid            NULL,
    cancelled_at            timestamptz     NULL,
    cancel_reason           varchar(200)    NULL,
    request_key             uuid            NOT NULL,
    request_hash            varchar(64)     NOT NULL,
    CONSTRAINT fk_expense_entered_by FOREIGN KEY (entered_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_expense_changed_by FOREIGN KEY (changed_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_expense_sender FOREIGN KEY (sender_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_expense_approved_by FOREIGN KEY (approved_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_expense_rejected_by FOREIGN KEY (rejected_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_expense_cancelled_by FOREIGN KEY (cancelled_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_expense_not_soft_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    -- BR-6: the fixed list of 14
    CONSTRAINT ck_expense_category CHECK (category IN ('ELECTRICITY', 'WATER', 'SECURITY', 'HOUSEKEEPING', 'REPAIRS_MAINTENANCE', 'LIFT',
        'STAFF_SALARIES', 'GARDEN_PEST_CONTROL', 'INSURANCE', 'TAXES_STATUTORY', 'AUDIT_LEGAL_PROFESSIONAL', 'EVENTS_FESTIVALS',
        'OFFICE_BANK_CHARGES', 'OTHER')),
    CONSTRAINT ck_expense_vendor CHECK (char_length(vendor) BETWEEN 2 AND 100),
    -- BR-8: 0.01 to 9,99,99,999.99
    CONSTRAINT ck_expense_amount CHECK (amount BETWEEN 0.01 AND 99999999.99),
    CONSTRAINT ck_expense_description CHECK (description IS NULL OR char_length(description) BETWEEN 1 AND 200),
    CONSTRAINT ck_expense_bill_number CHECK (bill_number IS NULL OR char_length(bill_number) BETWEEN 1 AND 30),
    CONSTRAINT ck_expense_payment_mode CHECK (payment_mode IS NULL OR payment_mode IN ('CASH', 'CHEQUE', 'UPI', 'BANK_TRANSFER')),
    CONSTRAINT ck_expense_payment_reference CHECK (payment_reference IS NULL OR char_length(payment_reference) BETWEEN 1 AND 35),
    CONSTRAINT ck_expense_status CHECK (status IN ('RECORDED', 'WAITING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_expense_changed CHECK ((changed_by_member_id IS NULL) = (changed_at IS NULL)),
    CONSTRAINT ck_expense_sender CHECK ((sender_member_id IS NULL) = (sent_at IS NULL) AND (sender_member_id IS NULL) = (submission_no = 0)),
    CONSTRAINT ck_expense_needs_sender CHECK (status NOT IN ('WAITING_APPROVAL', 'APPROVED', 'REJECTED') OR sender_member_id IS NOT NULL),
    CONSTRAINT ck_expense_approved_pair CHECK ((approved_by_member_id IS NULL) = (approved_at IS NULL)),
    -- approved by somebody exactly when the status is APPROVED; a cancelled expense keeps who approved it before
    CONSTRAINT ck_expense_approved CHECK (
        (status = 'APPROVED' AND approved_by_member_id IS NOT NULL)
        OR status = 'CANCELLED'
        OR (status NOT IN ('APPROVED', 'CANCELLED') AND approved_by_member_id IS NULL)),
    -- IS NOT NULL is needed on the reason: a CHECK whose answer is NULL (NULL BETWEEN ...) lets the row in
    CONSTRAINT ck_expense_rejected_shape CHECK (
        (rejected_by_member_id IS NULL AND rejected_at IS NULL AND reject_reason IS NULL)
        OR (rejected_by_member_id IS NOT NULL AND rejected_at IS NOT NULL AND reject_reason IS NOT NULL
            AND char_length(reject_reason) BETWEEN 5 AND 200)),
    CONSTRAINT ck_expense_rejected CHECK (status <> 'REJECTED' OR rejected_by_member_id IS NOT NULL),
    -- BR-4, the second guard behind the service: nobody approved or rejected what he sent
    CONSTRAINT ck_expense_not_self_approved CHECK (status <> 'APPROVED' OR approved_by_member_id <> sender_member_id),
    CONSTRAINT ck_expense_not_self_rejected CHECK (status <> 'REJECTED' OR rejected_by_member_id <> sender_member_id),
    CONSTRAINT ck_expense_cancelled CHECK (
        (status <> 'CANCELLED' AND cancelled_by_member_id IS NULL AND cancelled_at IS NULL AND cancel_reason IS NULL)
        OR (status = 'CANCELLED' AND cancelled_by_member_id IS NOT NULL AND cancelled_at IS NOT NULL
            AND cancel_reason IS NOT NULL AND char_length(cancel_reason) BETWEEN 5 AND 200)),
    CONSTRAINT ck_expense_hash CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_expense_id_society UNIQUE (id, society_id)
);
-- AC-1.7: the same form sent twice gives one expense (second guard behind the expense lock; expenses are never deleted)
CREATE UNIQUE INDEX ux_expense_request ON expense (society_id, request_key);
-- the list (newest date first) and the sums of a month or a financial year
CREATE INDEX ix_expense_society_date ON expense (society_id, expense_date DESC, id);
-- "n expenses wait for your approval" (AC-6.8)
CREATE INDEX ix_expense_waiting ON expense (society_id, sender_member_id) WHERE status = 'WAITING_APPROVAL';

-- One row per society, made at the first change; no row = approval Off (AC-5.1).
CREATE TABLE expense_settings (
    id                  uuid            PRIMARY KEY,
    society_id          uuid            NOT NULL CHECK (society_id <> '00000000-0000-0000-0000-000000000000')
                                        REFERENCES society (id),
    created_at          timestamptz     NOT NULL,
    created_by          varchar(64)     NOT NULL,
    updated_at          timestamptz     NOT NULL,
    updated_by          varchar(64)     NOT NULL,
    deleted_at          timestamptz     NULL,
    deleted_by          varchar(64)     NULL,
    version             bigint          NOT NULL DEFAULT 0,
    approval_required   boolean         NOT NULL DEFAULT false,
    CONSTRAINT ck_expense_settings_not_soft_deleted CHECK (deleted_at IS NULL AND deleted_by IS NULL),
    CONSTRAINT uq_expense_settings_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_expense_settings_society ON expense_settings (society_id);

ALTER TABLE expense ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON expense FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE expense_settings ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON expense_settings FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No DELETE grant: an expense is cancelled, never deleted (BR-5, BR-15).
GRANT SELECT, INSERT, UPDATE ON expense TO ${approle};
GRANT SELECT, INSERT, UPDATE ON expense_settings TO ${approle};
