-- F-003 T-13: the official data of the society (US-2). Columns are added to `society`; nothing is removed or changed.
-- Existing societies keep their name and get area_basis 'CARPET'; the address stays empty until the admin saves the profile.
-- pin_code, pan and gstin are varchar with a CHECK on the exact pattern (the pattern fixes the length), so Hibernate's
-- schema validation sees the same type as the entity.

ALTER TABLE society
    ADD COLUMN registration_no   varchar(50)  NULL,
    ADD COLUMN registration_date date         NULL,
    ADD COLUMN address_line1     varchar(150) NULL,
    ADD COLUMN address_line2     varchar(150) NULL,
    ADD COLUMN locality          varchar(150) NULL,
    ADD COLUMN city              varchar(80)  NULL,
    ADD COLUMN state_code        varchar(2)   NULL,
    ADD COLUMN pin_code          varchar(6)   NULL,
    ADD COLUMN email             varchar(254) NULL,
    ADD COLUMN phone             varchar(16)  NULL,
    ADD COLUMN pan               varchar(10)  NULL,
    ADD COLUMN gstin             varchar(15)  NULL,
    ADD COLUMN area_basis        varchar(20)  NOT NULL DEFAULT 'CARPET';

ALTER TABLE society
    ADD CONSTRAINT ck_society_state CHECK (state_code IS NULL OR state_code IN (
        'AN','AP','AR','AS','BR','CH','CT','DH','DL','GA','GJ','HP','HR','JH','JK','KA','KL','LA','LD','MH',
        'ML','MN','MP','MZ','NL','OD','PB','PY','RJ','SK','TN','TS','TR','UP','UK','WB')),
    ADD CONSTRAINT ck_society_pin   CHECK (pin_code IS NULL OR pin_code ~ '^[1-9][0-9]{5}$'),
    ADD CONSTRAINT ck_society_pan   CHECK (pan IS NULL OR pan ~ '^[A-Z]{5}[0-9]{4}[A-Z]$'),
    ADD CONSTRAINT ck_society_gstin CHECK (gstin IS NULL OR gstin ~ '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$'),
    ADD CONSTRAINT ck_society_phone CHECK (phone IS NULL OR phone ~ '^\+91[1-9][0-9]{9}$'),
    ADD CONSTRAINT ck_society_area_basis CHECK (area_basis IN ('CARPET', 'BUILT_UP', 'SUPER_BUILT_UP'));
