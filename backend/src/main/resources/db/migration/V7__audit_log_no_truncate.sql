-- F-002 fix round FR-5 (SEC-17): V4 says the audit log is append-only "by any statement", but TRUNCATE is not covered by a
-- row trigger. A statement trigger closes it, with the same function as V4 (V4 stays unchanged). Tests must never switch
-- this trigger off; they count only the rows of their own society or person.
CREATE TRIGGER trg_audit_log_no_truncate BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION audit_log_append_only();
