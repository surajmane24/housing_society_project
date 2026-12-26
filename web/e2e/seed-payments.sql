-- Test data for the payments browser tests (my-dues.spec.ts, F-005): needs seed-billing.sql first.
-- Nina Owner (+91 90000 00705) becomes an owner of BL-101 "since" two days from now (India), so every bill and payment made today
-- is from before her time (F-005 US-16): she sees an open bill of the flat, but no payment and no paid bill.
CREATE TEMP TABLE pay_society AS SELECT id FROM society ORDER BY created_at LIMIT 1;
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
VALUES ('b3000000-0000-4000-8000-000000000005', now(), 'e2e-seed', now(), 'e2e-seed', 0, 'Nina Owner', '+919000000705', 'u9000000705@example.in', 'en')
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status,
                            invited_by, invited_at, invite_expires_at, activated_at, roles_follow_links)
SELECT 'b4000000-0000-4000-8000-000000000005', s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       'b3000000-0000-4000-8000-000000000005', ARRAY['OWNER']::varchar[], 'ACTIVE', NULL, now(), now() + interval '30 days', now(), true
FROM pay_society s
ON CONFLICT DO NOTHING;
INSERT INTO flat_link (id, society_id, created_at, created_by, updated_at, updated_by, version, flat_id, member_id, tenancy_id,
                       relation, household, family_relation, is_primary, moved_in_on)
SELECT 'b6000000-0000-4000-8000-000000000015', s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       'b2000000-0000-4000-8000-000000000001', 'b4000000-0000-4000-8000-000000000005', NULL,
       'OWNER', 'OWNER', NULL, false, (now() AT TIME ZONE 'Asia/Kolkata')::date
FROM pay_society s
ON CONFLICT DO NOTHING;
