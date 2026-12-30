-- P1 fix round, batch 8 (B-044; design 4 and 5.7, ADR-016 amendment 2026-12-30): push tokens are stored encrypted, and the key is not in the database.
-- This migration has no key and must not need one: it only makes room. The application encrypts the rows that are there at its first start.

ALTER TABLE device_registration ALTER COLUMN push_token DROP NOT NULL;
-- 12 bytes nonce, the cipher text, 16 bytes tag (AES-256-GCM); the id of the row is bound in, so a value copied to another row does not open
ALTER TABLE device_registration ADD COLUMN push_token_cipher bytea NULL;
-- the number of the key, never the key
ALTER TABLE device_registration ADD COLUMN push_token_key smallint NULL;

-- A token stands in one of the two ways. push_token is dropped in a later release, when every server has encrypted its rows.
ALTER TABLE device_registration ADD CONSTRAINT ck_device_registration_token CHECK (
    (push_token IS NOT NULL AND push_token_cipher IS NULL AND push_token_key IS NULL)
    OR (push_token IS NULL AND push_token_cipher IS NOT NULL AND push_token_key IS NOT NULL AND push_token_key >= 1 AND octet_length(push_token_cipher) BETWEEN 29 AND 540));

-- Which society has rows with which key, and how many; without a key number: not encrypted yet. No id of a person or a phone and no token.
-- Caller: DeviceStore.keysInUse <- PushTokenEncryption.
CREATE FUNCTION hsp_rls.push_token_keys() RETURNS TABLE (society_id uuid, key_number smallint, devices bigint)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT d.society_id, d.push_token_key, count(*) FROM public.device_registration d GROUP BY d.society_id, d.push_token_key
$$;
REVOKE ALL ON FUNCTION hsp_rls.push_token_keys() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION hsp_rls.push_token_keys() TO ${approle};
