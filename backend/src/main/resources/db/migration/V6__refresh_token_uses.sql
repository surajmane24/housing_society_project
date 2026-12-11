-- F-002 fix round FR-4 (SEC-16, design 14.4): how often one renewal token was used. The first use is the normal renewal,
-- every further use inside the reuse window is recorded in the audit log, and use number 11 is refused (setting reuse-max-uses).
ALTER TABLE refresh_token ADD COLUMN uses smallint NOT NULL DEFAULT 0;
UPDATE refresh_token SET uses = 1 WHERE used_at IS NOT NULL;
