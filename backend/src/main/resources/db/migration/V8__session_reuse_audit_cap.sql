-- F-002 round 2 (SEC-23): one session could write an audit row for nearly every renewal. The service now records at most a
-- fixed number of SESSION_RENEWED_AGAIN rows per session and hour; these two columns count them. The renewal itself is never
-- refused because of the cap (AC-2.2: an honest person with many tabs is not logged out).
ALTER TABLE login_session ADD COLUMN reuse_audit_count smallint NOT NULL DEFAULT 0;
ALTER TABLE login_session ADD COLUMN reuse_audit_window_start timestamptz;
