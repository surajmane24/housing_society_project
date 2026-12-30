-- P1 fix round, batch 7 (B-065; design 4 and 5.6, ADR-017 amendment 2026-12-28): what the virus check said about a stored PDF.
-- The application stores a PDF only after a clean check. This table is the second guard: from the moment of this migration on it takes no PDF without one.
-- Pictures are not checked: they are made anew before they are stored (ADR-017 rule 6).

ALTER TABLE stored_file ADD COLUMN scan_result varchar(10) NULL;
ALTER TABLE stored_file ADD COLUMN scanned_at timestamptz NULL;

ALTER TABLE stored_file ADD CONSTRAINT ck_stored_file_scan_result CHECK (
    (scan_result IS NULL AND scanned_at IS NULL) OR (kind = 'PDF' AND scan_result IS NOT NULL AND scan_result = 'CLEAN' AND scanned_at IS NOT NULL));

-- A PDF that is there already stays as it is, without a result (default D-20), and can still be shown and taken away. So the check needs the moment of this
-- migration; a check that is not applied to old rows (NOT VALID) would refuse every later change of them. now() is one moment for the whole transaction, and
-- the table is locked until its end.
DO $$
BEGIN
    EXECUTE format('ALTER TABLE public.stored_file ADD CONSTRAINT ck_stored_file_pdf_scanned CHECK (kind <> ''PDF'' OR scan_result IS NOT NULL OR created_at < %L::timestamptz)',
                   to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US') || '+00');
END
$$;
