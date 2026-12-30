-- P1 fix round, B-028 (design 4, A-4): a person is only stored together with a membership. A person alone could not be seen, changed or deleted by
-- anybody, and his number counted as "in use" for ever. The check runs at the commit, so the two rows may be written in any order in one transaction.

-- 1. People of before without any membership. No screen can make one; a database in use has none. Who is referred to is not deleted: somebody must look
--    first. Only the number of them is named, never a person.
DO $$
DECLARE
    referred bigint;
BEGIN
    SELECT count(*) INTO referred
    FROM person p
    WHERE NOT EXISTS (SELECT 1 FROM society_member m WHERE m.person_id = p.id)
      AND (EXISTS (SELECT 1 FROM society_member m WHERE m.invited_by = p.id)
        OR EXISTS (SELECT 1 FROM login_session s WHERE s.person_id = p.id)
        OR EXISTS (SELECT 1 FROM known_device k WHERE k.person_id = p.id)
        OR EXISTS (SELECT 1 FROM email_confirmation e WHERE e.person_id = p.id));
    IF referred > 0 THEN
        RAISE EXCEPTION 'V34: % people have no membership and other rows refer to them; decide about them first', referred;
    END IF;
    DELETE FROM person p WHERE NOT EXISTS (SELECT 1 FROM society_member m WHERE m.person_id = p.id);
END
$$;

-- 2. SECURITY DEFINER: the application role sees only the memberships of its own society. A person who was deleted again in the same transaction is fine.
CREATE FUNCTION hsp_rls.person_needs_member() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.person p WHERE p.id = NEW.id)
       AND NOT EXISTS (SELECT 1 FROM public.society_member m WHERE m.person_id = NEW.id) THEN
        -- the words of PostgreSQL for a check constraint: GlobalExceptionHandler takes the name from them
        RAISE EXCEPTION 'a person needs a membership: violates check constraint "ck_person_has_member"'
            USING ERRCODE = 'check_violation', SCHEMA = 'public', TABLE = 'person', CONSTRAINT = 'ck_person_has_member';
    END IF;
    RETURN NULL;
END
$$;

REVOKE ALL ON FUNCTION hsp_rls.person_needs_member() FROM PUBLIC;

CREATE CONSTRAINT TRIGGER ck_person_has_member AFTER INSERT ON person
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION hsp_rls.person_needs_member();
