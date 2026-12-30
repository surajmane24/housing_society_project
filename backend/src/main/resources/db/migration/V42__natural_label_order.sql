-- P1 fix round, batch 11 (B-043; design 4 and 5.8): flat labels in natural order, A-2 before A-10. The key of a label stands beside it in a stored
-- generated column, so the database sorts by it, across the pages of a list, and no code has to fill it.

-- The key: small letters, and every run of digits filled up with zeros to 30 digits. A stored label has at most 30 characters, so no run is longer; a longer one
-- would be kept whole. [0-9] and COLLATE "C" on purpose: the answer never depends on the language settings of the server, and letters outside a to z stay as they are.
-- com.hsp.common.paging.FlatLabelOrder does the same in Java for the lists that are not sorted by the database; NaturalOrderIT compares the two.
CREATE FUNCTION hsp_natural_key(label text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    AS $$ SELECT pg_catalog.regexp_replace(pg_catalog.regexp_replace(pg_catalog.lower(label COLLATE "C"), '([0-9]+)', pg_catalog.repeat('0', 30) || '\1', 'g'),
                                           '0*([0-9]{30,})', '\1', 'g') $$;
-- whoever writes a row computes its key
REVOKE ALL ON FUNCTION hsp_natural_key(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_natural_key(text) TO ${approle};

-- Each of these steps writes its table anew, once, and nobody can read or write the table meanwhile. The migration step runs while the server is stopped (ADR-019).
-- The rights on the tables and their row level security cover the new columns as they are.
ALTER TABLE wing          ADD COLUMN code_sort       text COLLATE "C" GENERATED ALWAYS AS (hsp_natural_key(code)) STORED;
ALTER TABLE flat          ADD COLUMN number_sort     text COLLATE "C" GENERATED ALWAYS AS (hsp_natural_key(number)) STORED;
ALTER TABLE bill          ADD COLUMN flat_label_sort text COLLATE "C" GENERATED ALWAYS AS (hsp_natural_key(flat_label)) STORED;
ALTER TABLE payment       ADD COLUMN flat_label_sort text COLLATE "C" GENERATED ALWAYS AS (hsp_natural_key(flat_label)) STORED;
ALTER TABLE bill_run_skip ADD COLUMN flat_label_sort text COLLATE "C" GENERATED ALWAYS AS (hsp_natural_key(flat_label)) STORED;
