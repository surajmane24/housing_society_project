-- Test data for the Tester's slice B browser tests (people-tester.spec.ts): one ACTIVE person for each of the roles Treasurer,
-- Committee member, Tenant and a second Society Admin in the existing society (mobile numbers +91 90000 00301 to 00304),
-- and a SECOND society "Blue Hills Society" with an admin and an owner (+91 90000 00401, 00402), to test that nobody sees
-- the other society. Invented people. Run against the LOCAL test database only; run by people-tester.spec.ts itself.
INSERT INTO society (id, created_at, created_by, updated_at, updated_by, version, name)
SELECT '33333333-3333-4333-8333-333333333333', now(), 'e2e-seed', now(), 'e2e-seed', 0, 'Blue Hills Society'
WHERE NOT EXISTS (SELECT 1 FROM society WHERE name = 'Blue Hills Society');
CREATE TEMP TABLE seed_roles (n int, nm text, mob text, roles text[], flat text, soc text);
INSERT INTO seed_roles VALUES
  (1, 'QA Treasurer',  '+919000000301', ARRAY['TREASURER'],        NULL,    'A'),
  (2, 'QA Committee',  '+919000000302', ARRAY['COMMITTEE_MEMBER'], NULL,    'A'),
  (3, 'QA Tenant',     '+919000000303', ARRAY['TENANT'],           'T-303', 'A'),
  (4, 'QA Admin Two',  '+919000000304', ARRAY['SOCIETY_ADMIN'],    NULL,    'A'),
  (5, 'Blue Admin',    '+919000000401', ARRAY['SOCIETY_ADMIN'],    NULL,    'B'),
  (6, 'Bela Bluehills','+919000000402', ARRAY['OWNER'],            'B-402', 'B');
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
SELECT ('77777777-7777-4777-8777-77777777770' || n)::uuid, now(), 'e2e-seed', now(), 'e2e-seed', 0, nm, mob, 'u' || right(mob, 10) || '@example.in', 'en'
FROM seed_roles ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles,
                            flat_label, status, invited_by, invited_at, invite_expires_at, activated_at)
SELECT ('88888888-8888-4888-8888-88888888880' || n)::uuid,
       CASE soc WHEN 'A' THEN (SELECT id FROM society WHERE name <> 'Blue Hills Society' ORDER BY created_at LIMIT 1)
                ELSE '33333333-3333-4333-8333-333333333333'::uuid END,
       now(), 'e2e-seed', now(), 'e2e-seed', 0, (SELECT id FROM person WHERE mobile = seed_roles.mob), roles, flat, 'ACTIVE',
       NULL, now(), now() + interval '30 days', now()
FROM seed_roles
WHERE NOT EXISTS (SELECT 1 FROM society_member WHERE person_id = (SELECT id FROM person WHERE mobile = seed_roles.mob))
ON CONFLICT DO NOTHING;
