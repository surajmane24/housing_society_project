-- F-012.1 T-25 (design 16.9, A-14): how references of payments are compared. Banks write one reference with zeros or letters in front; the reference itself stays as it was written.

-- The key: the run of digits at the end without zeros in front, when 8 or more digits are left; otherwise the whole reference without zeros in front; zeros only stay as they are.
-- [0-9] as a list of characters on purpose: the answer never depends on the language settings of the server. com.hsp.billing.service.ReferenceKey does the same in Java;
-- ReferenceKeyIT compares the two.
CREATE FUNCTION hsp_reference_key(reference text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    AS $$ SELECT CASE
        WHEN pg_catalog.length(pg_catalog.ltrim(pg_catalog.substr(reference, pg_catalog.length(pg_catalog.rtrim(reference, '0123456789')) + 1), '0')) >= 8
            THEN pg_catalog.ltrim(pg_catalog.substr(reference, pg_catalog.length(pg_catalog.rtrim(reference, '0123456789')) + 1), '0')
        ELSE coalesce(nullif(pg_catalog.ltrim(reference, '0'), ''), reference) END $$;
-- whoever writes a row computes its key
REVOKE ALL ON FUNCTION hsp_reference_key(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_reference_key(text) TO ${approle};

-- The key stands beside the reference in a stored generated column, as the key of a flat label does since V42. An index over the function alone would not be used: under row level
-- security PostgreSQL puts only leakproof functions into an index condition, and a function like this one cannot be made leakproof without a superuser.
-- Each of these steps writes its table anew, once; no value of it changes. The migration step runs while the server is stopped (ADR-019).
ALTER TABLE payment        ADD COLUMN reference_key text GENERATED ALWAYS AS (hsp_reference_key(reference)) STORED;
-- of the reference that is used: the one a person typed goes before the one that was read
ALTER TABLE statement_line ADD COLUMN reference_key text GENERATED ALWAYS AS (hsp_reference_key(coalesce(reference_typed, reference))) STORED;

CREATE INDEX ix_payment_reference_key ON payment (society_id, reference_key) WHERE reference_key IS NOT NULL AND status = 'RECORDED';
CREATE INDEX ix_statement_line_reference_key ON statement_line (society_id, reference_key) WHERE reference_key IS NOT NULL;

-- Nothing looks for a whole reference as it is written any more.
DROP INDEX ix_payment_reference;
DROP INDEX ix_statement_line_reference;
DROP INDEX ix_statement_line_reference_typed;
