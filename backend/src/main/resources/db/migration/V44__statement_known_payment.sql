-- F-012.1 design 13.8 (A-4, A-5): a line keeps the payment it points to in a column of its own, so that a reversal finds every line that the payment hid, without reading
-- jsonb. No new table, no new grant: the column is under the policy and the grants of statement_line (V43).
ALTER TABLE statement_line ADD COLUMN known_payment_id uuid NULL;
ALTER TABLE statement_line ADD CONSTRAINT fk_statement_line_known_payment FOREIGN KEY (known_payment_id, society_id) REFERENCES payment (id, society_id);
CREATE INDEX ix_statement_line_known_payment ON statement_line (society_id, known_payment_id) WHERE known_payment_id IS NOT NULL;
-- the twins of a typed reference; the one for the reference that was read is in V43
CREATE INDEX ix_statement_line_reference_typed ON statement_line (society_id, reference_typed) WHERE reference_typed IS NOT NULL;

-- A-5: "Already recorded" is the sixth reason to set a line aside; like the others it needs no note.
ALTER TABLE statement_line DROP CONSTRAINT ck_statement_line_set_aside_reason;
ALTER TABLE statement_line ADD CONSTRAINT ck_statement_line_set_aside_reason CHECK (set_aside_reason IS NULL
    OR set_aside_reason IN ('INTEREST', 'CASH_OR_CHEQUE_RECORDED', 'PAYMENT_GATEWAY', 'OTHER_INCOME', 'ALREADY_RECORDED')
    OR (set_aside_reason = 'OTHER' AND set_aside_note IS NOT NULL));
