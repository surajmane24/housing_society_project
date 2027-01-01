-- F-012.1 part 1 (design 6, ADR-020): bank accounts, statements and their money-in lines, remembered payers, record runs. Six society tables with row-level security,
-- policy and grants here and six lines in RlsInventoryIT.EXPECTED. The file itself is never stored; money paid out and balances are in no table (AC-11.2).
-- The link between a line and its payment is here (statement_line_part.payment_id), payment gets no column. Nothing is deleted by the application: a delete is soft
-- and empties the texts at once; hsp_rls.purge_statement_texts() empties the rest.

CREATE TABLE bank_account (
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
    name                    varchar(40)     NOT NULL,
    -- the full number is never asked for (AC-1.1)
    last4                   char(4)         NOT NULL,
    active                  boolean         NOT NULL DEFAULT true,
    -- heading words and columns as confirmed (AC-2.5); no cell of a statement
    layout                  jsonb           NULL,
    CONSTRAINT ck_bank_account_name CHECK (char_length(name) BETWEEN 2 AND 40),
    CONSTRAINT ck_bank_account_last4 CHECK (last4 ~ '^[0-9]{4}$'),
    CONSTRAINT ck_bank_account_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_bank_account_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_bank_account_name ON bank_account (society_id, lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE bank_statement (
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
    bank_account_id         uuid            NOT NULL,
    -- runs of 5 or more digits are replaced before it is stored: a file name from a bank often holds the account number
    file_name               varchar(80)     NOT NULL,
    period_from             date            NULL,
    period_to               date            NULL,
    rows_read               integer         NOT NULL,
    rows_skipped            integer         NOT NULL,
    known_lines             integer         NOT NULL,
    uploaded_by_member_id   uuid            NOT NULL,
    uploaded_at             timestamptz     NOT NULL,
    request_key             uuid            NOT NULL,
    CONSTRAINT fk_bank_statement_account FOREIGN KEY (bank_account_id, society_id) REFERENCES bank_account (id, society_id),
    CONSTRAINT fk_bank_statement_uploaded_by FOREIGN KEY (uploaded_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_bank_statement_file_name CHECK (char_length(file_name) BETWEEN 1 AND 80 AND file_name !~ '[0-9]{5}'),
    CONSTRAINT ck_bank_statement_period CHECK ((period_from IS NULL) = (period_to IS NULL) AND (period_from IS NULL OR period_from <= period_to)),
    CONSTRAINT ck_bank_statement_counts CHECK (rows_read >= 0 AND rows_skipped BETWEEN 0 AND rows_read AND known_lines BETWEEN 0 AND rows_read),
    -- for the key of a line: its bank account is that of its statement
    CONSTRAINT uq_bank_statement_account UNIQUE (id, bank_account_id, society_id),
    CONSTRAINT ck_bank_statement_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_bank_statement_id_society UNIQUE (id, society_id)
);
-- the same save twice is one statement
CREATE UNIQUE INDEX ux_bank_statement_request ON bank_statement (society_id, request_key);
CREATE INDEX ix_bank_statement_account ON bank_statement (society_id, bank_account_id, period_from);
-- the purge
CREATE INDEX ix_bank_statement_uploaded ON bank_statement (uploaded_at);

CREATE TABLE statement_record_run (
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
    statement_id            uuid            NOT NULL,
    started_by_member_id    uuid            NOT NULL,
    lines                   integer         NOT NULL,
    payments                integer         NOT NULL,
    total                   numeric(14, 2)  NOT NULL,
    request_key             uuid            NOT NULL,
    request_hash            char(64)        NOT NULL,
    -- the results are counted from the lines
    finished_at             timestamptz     NULL,
    CONSTRAINT fk_statement_record_run_statement FOREIGN KEY (statement_id, society_id) REFERENCES bank_statement (id, society_id),
    CONSTRAINT fk_statement_record_run_started_by FOREIGN KEY (started_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT ck_statement_record_run_counts CHECK (lines > 0 AND payments >= lines AND total > 0),
    CONSTRAINT ck_statement_record_run_hash CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_statement_record_run_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_statement_record_run_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_statement_record_run_request ON statement_record_run (society_id, request_key);

CREATE TABLE statement_line (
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
    statement_id            uuid            NOT NULL,
    bank_account_id         uuid            NOT NULL,
    row_no                  integer         NOT NULL,
    txn_date                date            NOT NULL,
    amount                  numeric(12, 2)  NOT NULL,
    -- keyed hash of bank account, date, amount, reference and text (D-4); it stays when the text is emptied, so the same line is still recognised
    line_key                char(64)        NOT NULL,
    occurrence              smallint        NOT NULL,
    reference               varchar(35)     NULL,
    reference_typed         varchar(35)     NULL,
    bank_text               varchar(500)    NULL,
    payer_name              varchar(100)    NULL,
    upi_id                  varchar(100)    NULL,
    texts_removed_at        timestamptz     NULL,
    kind                    varchar(10)     NOT NULL,
    mode                    varchar(15)     NOT NULL,
    state                   varchar(20)     NOT NULL,
    flat_id                 uuid            NULL,
    -- reasons, suggestions, known payment: codes and ids only, no text of the bank
    match                   jsonb           NULL,
    chosen_by_member_id     uuid            NULL,
    chosen_at               timestamptz     NULL,
    received_from           varchar(100)    NULL,
    received_from_source    varchar(10)     NULL,
    hold                    boolean         NOT NULL DEFAULT false,
    recorded_amount         numeric(12, 2)  NOT NULL DEFAULT 0,
    set_aside_reason        varchar(30)     NULL,
    set_aside_note          varchar(200)    NULL,
    set_aside_by_member_id  uuid            NULL,
    set_aside_at            timestamptz     NULL,
    run_id                  uuid            NULL,
    run_outcome             varchar(15)     NULL,
    last_failure            varchar(40)     NULL,
    CONSTRAINT fk_statement_line_statement FOREIGN KEY (statement_id, bank_account_id, society_id) REFERENCES bank_statement (id, bank_account_id, society_id),
    CONSTRAINT fk_statement_line_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_statement_line_chosen_by FOREIGN KEY (chosen_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_statement_line_set_aside_by FOREIGN KEY (set_aside_by_member_id, society_id) REFERENCES society_member (id, society_id),
    CONSTRAINT fk_statement_line_run FOREIGN KEY (run_id, society_id) REFERENCES statement_record_run (id, society_id),
    CONSTRAINT ck_statement_line_row CHECK (row_no > 0),
    CONSTRAINT ck_statement_line_amount CHECK (amount > 0),
    CONSTRAINT ck_statement_line_key CHECK (line_key ~ '^[0-9a-f]{64}$' AND occurrence > 0),
    CONSTRAINT ck_statement_line_reference CHECK ((reference IS NULL OR reference ~ '^[A-Z0-9]{6,35}$') AND (reference_typed IS NULL OR reference_typed ~ '^[A-Z0-9]{6,35}$')),
    CONSTRAINT ck_statement_line_texts_removed CHECK (texts_removed_at IS NULL OR (bank_text IS NULL AND payer_name IS NULL AND upi_id IS NULL)),
    CONSTRAINT ck_statement_line_kind CHECK (kind IN ('TRANSFER', 'CHEQUE', 'CASH')),
    CONSTRAINT ck_statement_line_mode CHECK (mode IN ('UPI', 'BANK_TRANSFER')),
    -- AC-5.1
    CONSTRAINT ck_statement_line_state CHECK (state IN ('MATCHED', 'CHECK', 'NO_MATCH', 'ALREADY_RECORDED', 'RECORDED', 'SET_ASIDE', 'DATE_NOT_ALLOWED')),
    CONSTRAINT ck_statement_line_chosen CHECK ((chosen_by_member_id IS NULL) = (chosen_at IS NULL)),
    CONSTRAINT ck_statement_line_received_from CHECK ((received_from IS NULL) = (received_from_source IS NULL)
        AND (received_from_source IS NULL OR received_from_source IN ('OWNER', 'TYPED', 'BANK_TEXT'))),
    -- at most the amount of the line becomes payments, whatever the code does (BR-10)
    CONSTRAINT ck_statement_line_recorded CHECK (recorded_amount BETWEEN 0 AND amount),
    CONSTRAINT ck_statement_line_set_aside CHECK ((state = 'SET_ASIDE') = (set_aside_reason IS NOT NULL)
        AND (set_aside_reason IS NULL) = (set_aside_by_member_id IS NULL) AND (set_aside_reason IS NULL) = (set_aside_at IS NULL)
        AND (set_aside_note IS NULL OR (set_aside_reason IS NOT NULL AND char_length(set_aside_note) BETWEEN 5 AND 200))),
    CONSTRAINT ck_statement_line_set_aside_reason CHECK (set_aside_reason IS NULL
        OR set_aside_reason IN ('INTEREST', 'CASH_OR_CHEQUE_RECORDED', 'PAYMENT_GATEWAY', 'OTHER_INCOME')
        OR (set_aside_reason = 'OTHER' AND set_aside_note IS NOT NULL)),
    CONSTRAINT ck_statement_line_run CHECK (run_outcome IS NULL OR (run_id IS NOT NULL AND run_outcome IN ('RECORDED', 'ALREADY_DONE', 'FAILED'))),
    CONSTRAINT ck_statement_line_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_statement_line_id_society UNIQUE (id, society_id)
);
-- BR-9, AC-4.1: the same line of the same bank account is stored once, whatever file it comes in (D-4)
CREATE UNIQUE INDEX ux_statement_line_key ON statement_line (bank_account_id, line_key, occurrence) WHERE deleted_at IS NULL;
CREATE INDEX ix_statement_line_list ON statement_line (society_id, statement_id, state, txn_date, row_no);
CREATE INDEX ix_statement_line_run ON statement_line (society_id, run_id) WHERE run_outcome IS NULL;
CREATE INDEX ix_statement_line_reference ON statement_line (society_id, reference);
CREATE INDEX ix_statement_line_open ON statement_line (society_id) WHERE state IN ('MATCHED', 'CHECK', 'NO_MATCH', 'DATE_NOT_ALLOWED');
-- the purge
CREATE INDEX ix_statement_line_texts ON statement_line (statement_id) WHERE texts_removed_at IS NULL;

CREATE TABLE statement_line_part (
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
    line_id                 uuid            NOT NULL,
    part_no                 smallint        NOT NULL,
    flat_id                 uuid            NOT NULL,
    amount                  numeric(12, 2)  NOT NULL,
    -- the Idempotency-Key of its payment: payment.request_key is unique too, so one part never gives two payments
    request_key             uuid            NOT NULL,
    payment_id              uuid            NULL,
    status                  varchar(20)     NOT NULL,
    CONSTRAINT fk_statement_line_part_line FOREIGN KEY (line_id, society_id) REFERENCES statement_line (id, society_id),
    CONSTRAINT fk_statement_line_part_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT fk_statement_line_part_payment FOREIGN KEY (payment_id, society_id) REFERENCES payment (id, society_id),
    CONSTRAINT ck_statement_line_part_no CHECK (part_no > 0),
    CONSTRAINT ck_statement_line_part_amount CHECK (amount > 0),
    CONSTRAINT ck_statement_line_part_status CHECK (status IN ('PLANNED', 'RECORDED', 'REVERSED_MISTAKE', 'REVERSED_FAILED')),
    CONSTRAINT ck_statement_line_part_payment CHECK ((status = 'PLANNED') = (payment_id IS NULL)),
    -- a part with a payment is never taken away
    CONSTRAINT ck_statement_line_part_kept CHECK (payment_id IS NULL OR deleted_at IS NULL),
    CONSTRAINT ck_statement_line_part_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_statement_line_part_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_statement_line_part_no ON statement_line_part (line_id, part_no) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX ux_statement_line_part_request ON statement_line_part (society_id, request_key);
CREATE UNIQUE INDEX ux_statement_line_part_payment ON statement_line_part (payment_id);

CREATE TABLE remembered_payer (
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
    kind                    varchar(10)     NOT NULL,
    -- keyed hash of kind and payer; random when the payer is forgotten
    payer_key               char(64)        NOT NULL,
    payer_text              varchar(100)    NULL,
    flat_id                 uuid            NOT NULL,
    last_used_on            date            NOT NULL,
    uses                    integer         NOT NULL,
    CONSTRAINT fk_remembered_payer_flat FOREIGN KEY (flat_id, society_id) REFERENCES flat (id, society_id),
    CONSTRAINT ck_remembered_payer_kind CHECK (kind IN ('UPI_ID', 'NAME')),
    CONSTRAINT ck_remembered_payer_key CHECK (payer_key ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_remembered_payer_uses CHECK (uses > 0),
    -- a forgotten payer has no text
    CONSTRAINT ck_remembered_payer_text CHECK ((payer_text IS NULL) = (deleted_at IS NOT NULL)),
    CONSTRAINT ck_remembered_payer_deleted CHECK ((deleted_at IS NULL) = (deleted_by IS NULL)),
    CONSTRAINT uq_remembered_payer_id_society UNIQUE (id, society_id)
);
CREATE UNIQUE INDEX ux_remembered_payer_flat ON remembered_payer (society_id, payer_key, flat_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_remembered_payer_flat ON remembered_payer (society_id, flat_id);
-- the purge
CREATE INDEX ix_remembered_payer_last_used ON remembered_payer (last_used_on) WHERE deleted_at IS NULL;

ALTER TABLE bank_account ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bank_account FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE bank_statement ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON bank_statement FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE statement_record_run ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON statement_record_run FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE statement_line ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON statement_line FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE statement_line_part ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON statement_line_part FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
ALTER TABLE remembered_payer ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON remembered_payer FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
-- No DELETE: a delete is soft.
GRANT SELECT, INSERT, UPDATE ON bank_account, bank_statement, statement_record_run, statement_line, statement_line_part, remembered_payer TO ${approle};

-- The counted actions of the four new request limits (V35).
ALTER TABLE action_attempt DROP CONSTRAINT ck_action_attempt_action;
ALTER TABLE action_attempt ADD CONSTRAINT ck_action_attempt_action CHECK (action IN ('PEOPLE_ADMIN', 'PEOPLE_ADMIN_NOTED', 'FAMILY_ADDED', 'FAMILY_REFUSED',
    'FAMILY_NOTED', 'EMAIL_CHANGE', 'EMAIL_CHANGE_NOTED',
    'IMPORT_PREVIEW', 'IMPORT_PREVIEW_NOTED', 'IMPORT_PREVIEW_SOC_NOTED', 'IMPORT_RUN', 'IMPORT_RUN_NOTED', 'IMPORT_RUN_SOC_NOTED',
    'IMPORT_ERRFILE', 'IMPORT_ERRFILE_NOTED', 'IMPORT_ERRFILE_SOC_NOTED', 'BILLRUN_PREVIEW', 'BILLRUN_PREVIEW_NOTED',
    'REMINDER_PREVIEW', 'REMINDER_PREVIEW_NOTED', 'REMINDER_SEND', 'REMINDER_SEND_NOTED', 'READS', 'READS_NOTED', 'RENEWED_AGAIN',
    'HEAVY_PICTURE', 'HEAVY_PICTURE_NOTED',
    'STMT_FILE', 'STMT_FILE_NOTED', 'STMT_FILE_SOC_NOTED', 'STMT_ROWS', 'STMT_ROWS_NOTED', 'STMT_MATCH', 'STMT_MATCH_NOTED', 'STMT_RECORD', 'STMT_RECORD_NOTED'));

-- Retention (D-14, AC-11.3, AC-8.7): no parameters, the ages are fixed here, so no caller can shorten or lengthen them. Lines keep date, amount, key, reference, state
-- and parts. "Received from" goes too when it was typed or taken from the bank text, because that is the name of a payer; the owner's name stays. The version is
-- raised, so a change that read a row before is refused and cannot write the text back. Caller: StatementStore.purge <- StatementCleanupJob.
CREATE FUNCTION hsp_rls.purge_statement_texts() RETURNS integer
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    n integer;
    m integer;
BEGIN
    UPDATE public.statement_line l
       SET bank_text = NULL, payer_name = NULL, upi_id = NULL, texts_removed_at = now(),
           received_from = CASE WHEN l.received_from_source = 'OWNER' THEN l.received_from END,
           received_from_source = CASE WHEN l.received_from_source = 'OWNER' THEN 'OWNER' END,
           updated_at = now(), updated_by = 'system', version = l.version + 1
      FROM public.bank_statement s
     WHERE s.id = l.statement_id AND l.texts_removed_at IS NULL
       AND (s.uploaded_at < now() - interval '12 months' OR s.deleted_at IS NOT NULL OR l.deleted_at IS NOT NULL);
    GET DIAGNOSTICS n = ROW_COUNT;
    UPDATE public.remembered_payer p
       SET payer_text = NULL, payer_key = replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', ''),
           deleted_at = now(), deleted_by = 'system', updated_at = now(), updated_by = 'system', version = p.version + 1
     WHERE p.deleted_at IS NULL
       AND (p.last_used_on < (now() AT TIME ZONE 'Asia/Kolkata')::date - interval '24 months'
            OR EXISTS (SELECT 1 FROM public.flat f WHERE f.id = p.flat_id AND f.deleted_at IS NOT NULL));
    GET DIAGNOSTICS m = ROW_COUNT;
    RETURN n + m;
END
$$;
REVOKE ALL ON FUNCTION hsp_rls.purge_statement_texts() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.purge_statement_texts() TO ${approle};
