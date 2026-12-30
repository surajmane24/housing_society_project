-- P1 fix round, B-004 part 1 (design 4 and 5.2): the counted actions of the request limits. A name ending in _NOTED is the row that remembers that the refusal
-- of a person was recorded, _SOC_NOTED the same for the limit of a whole society. RENEWED_AGAIN counts audit rows (SEC-25) and refuses nothing.
-- HEAVY_PICTURE counts pictures that ended at the time limit (F-009 SEC-2); the uploads themselves stay in upload_attempt.
ALTER TABLE action_attempt DROP CONSTRAINT ck_action_attempt_action;
ALTER TABLE action_attempt ADD CONSTRAINT ck_action_attempt_action CHECK (action IN ('PEOPLE_ADMIN', 'PEOPLE_ADMIN_NOTED', 'FAMILY_ADDED', 'FAMILY_REFUSED',
    'FAMILY_NOTED', 'EMAIL_CHANGE', 'EMAIL_CHANGE_NOTED',
    'IMPORT_PREVIEW', 'IMPORT_PREVIEW_NOTED', 'IMPORT_PREVIEW_SOC_NOTED', 'IMPORT_RUN', 'IMPORT_RUN_NOTED', 'IMPORT_RUN_SOC_NOTED',
    'IMPORT_ERRFILE', 'IMPORT_ERRFILE_NOTED', 'IMPORT_ERRFILE_SOC_NOTED', 'BILLRUN_PREVIEW', 'BILLRUN_PREVIEW_NOTED',
    'REMINDER_PREVIEW', 'REMINDER_PREVIEW_NOTED', 'REMINDER_SEND', 'REMINDER_SEND_NOTED', 'READS', 'READS_NOTED', 'RENEWED_AGAIN',
    'HEAVY_PICTURE', 'HEAVY_PICTURE_NOTED'));

-- the count of a whole society
CREATE INDEX ix_action_attempt_society ON action_attempt (society_id, action, attempted_at DESC);
