-- Test data for the Tester's browser tests (explore.spec.ts): six ACTIVE owners "QA Person 201" to "QA Person 206" in the
-- existing society, mobile numbers +91 90000 00201 to 00206. Invented people. Run against the LOCAL test database only; it is
-- also run by e2e/global-setup.ts before every test run, so a newly created database needs nothing else (FR-10).
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
SELECT ('11111111-1111-4111-8111-1111111112' || lpad(n::text, 2, '0'))::uuid, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       'QA Person 2' || lpad(n::text, 2, '0'), '+919000000' || (200 + n), 'u9000000' || (200 + n) || '@example.in', 'en'
FROM generate_series(1, 6) AS n
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles,
                            flat_label, status, invited_by, invited_at, invite_expires_at, activated_at)
SELECT ('22222222-2222-4222-8222-2222222222' || lpad(n::text, 2, '0'))::uuid, s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       ('11111111-1111-4111-8111-1111111112' || lpad(n::text, 2, '0'))::uuid, ARRAY['OWNER']::varchar[], 'C-20' || n, 'ACTIVE',
       NULL, now(), now() + interval '30 days', now()
FROM generate_series(1, 6) AS n, (SELECT id FROM society ORDER BY created_at LIMIT 1) AS s
WHERE NOT EXISTS (SELECT 1 FROM society_member WHERE id = ('22222222-2222-4222-8222-2222222222' || lpad(n::text, 2, '0'))::uuid);
