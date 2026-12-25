-- seed.sh runs this once per range of numbers (:first to :last). The ids are made from the number, so a second run adds nothing.
INSERT INTO society (id, created_at, created_by, updated_at, updated_by, version, name)
VALUES ('10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, 'Load Test Society')
ON CONFLICT DO NOTHING;
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, language)
SELECT ('10ad0001-0000-4000-8000-00' || n)::uuid, now(), 'load-test', now(), 'load-test', 0, 'Load Person ' || n, '+91' || n, 'en'
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status,
                            invited_at, invite_expires_at, activated_at, first_login_at)
SELECT ('10ad0002-0000-4000-8000-00' || n)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0,
       ('10ad0001-0000-4000-8000-00' || n)::uuid, ARRAY['SOCIETY_ADMIN']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now(), now()
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;
