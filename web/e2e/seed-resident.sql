-- Test data for the browser tests (F-002): one ACTIVE resident (Owner) in the existing society, so that the "no access"
-- screen and the menu without "People" can be checked. Invented person. Run against the LOCAL test database only:
--   docker exec -i hsp-postgres-1 psql -U hsp -d hsp_f002_web -1 -f - < web/e2e/seed-resident.sql
-- Log in with +91 90000 00102 (the code appears in Mailpit, http://localhost:8025).
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
VALUES ('11111111-1111-4111-8111-111111111102', now(), 'e2e-seed', now(), 'e2e-seed', 0, 'Ravi Kulkarni', '+919000000102', 'u9000000102@example.in', 'en')
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles,
                            flat_label, status, invited_by, invited_at, invite_expires_at, activated_at)
SELECT '22222222-2222-4222-8222-222222222102', s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       '11111111-1111-4111-8111-111111111102', ARRAY['OWNER']::varchar[], 'B-101', 'ACTIVE', NULL, now(),
       now() + interval '30 days', now()
FROM society s
WHERE NOT EXISTS (SELECT 1 FROM society_member WHERE id = '22222222-2222-4222-8222-222222222102')
LIMIT 1;
