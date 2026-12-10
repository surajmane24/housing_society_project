-- F-002 T-4: append-only audit log (BR-13). It holds no code, no token and no full mobile number.
CREATE TABLE audit_log (
    id          uuid         PRIMARY KEY,
    occurred_at timestamptz  NOT NULL,
    society_id  uuid         NULL,
    action      varchar(50)  NOT NULL,
    actor       varchar(64)  NOT NULL,   -- person id, 'operator' or 'system'
    target_type varchar(40)  NULL,
    target_id   uuid         NULL,
    request_id  varchar(64)  NULL,
    detail      jsonb        NULL
);
CREATE INDEX ix_audit_log_society_time ON audit_log (society_id, occurred_at DESC);
CREATE INDEX ix_audit_log_target       ON audit_log (target_id);

-- Append-only: no change and no delete, by any statement (also from a bug).
CREATE FUNCTION audit_log_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only';
END;
$$;
CREATE TRIGGER trg_audit_log_append_only BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION audit_log_append_only();
