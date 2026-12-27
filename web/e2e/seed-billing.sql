-- Test data for the billing browser tests (billing.spec.ts, F-004): wing BL with four flats and invented people in the existing
-- society. Run against the LOCAL test database only; billing.spec.ts runs it itself (and removes it again), so nothing else has to
-- be prepared. Mobile numbers +91 90000 00701 to 00704.
--   BL-101  850.00 sq.ft residential   owner Asha Rao (primary)
--   BL-102  900.00 sq.ft residential   owner Bela Joshi (primary), tenant Vikram Shah since the 1st of this month (rented)
--   BL-G01  300.00 sq.ft commercial    no owner recorded
--   BL-103  700.00 sq.ft residential   owner Bela Joshi (primary), family member Meera Joshi
CREATE TEMP TABLE bl_society AS SELECT id FROM society ORDER BY created_at LIMIT 1;

INSERT INTO wing (id, society_id, created_at, created_by, updated_at, updated_by, version, code, name)
SELECT 'b1000000-0000-4000-8000-000000000001', id, now(), 'e2e-seed', now(), 'e2e-seed', 0, 'BL', 'Billing wing' FROM bl_society
ON CONFLICT DO NOTHING;

CREATE TEMP TABLE bl_flat (n int, num text, area numeric, type text, use text);
INSERT INTO bl_flat VALUES (1, '101', 850.00, 'TWO_BHK', 'RESIDENTIAL'), (2, '102', 900.00, 'TWO_BHK', 'RESIDENTIAL'),
  (3, 'G01', 300.00, 'SHOP', 'COMMERCIAL'), (4, '103', 700.00, 'TWO_BHK', 'RESIDENTIAL');
INSERT INTO flat (id, society_id, created_at, created_by, updated_at, updated_by, version, wing_id, number, floor, type, use, area, owner_lives_here)
SELECT ('b2000000-0000-4000-8000-00000000000' || n)::uuid, s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       'b1000000-0000-4000-8000-000000000001', num, 1, type, use, area, (n <> 2)
FROM bl_flat, bl_society s
ON CONFLICT DO NOTHING;

CREATE TEMP TABLE bl_person (n int, nm text, mob text, role text);
INSERT INTO bl_person VALUES (1, 'Asha Rao', '+919000000701', 'OWNER'), (2, 'Bela Joshi', '+919000000702', 'OWNER'),
  (3, 'Vikram Shah', '+919000000703', 'TENANT'), (4, 'Meera Joshi', '+919000000704', 'FAMILY_MEMBER');
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
SELECT ('b3000000-0000-4000-8000-00000000000' || n)::uuid, now(), 'e2e-seed', now(), 'e2e-seed', 0, nm, mob, 'u' || right(mob, 10) || '@example.in', 'en' FROM bl_person
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status,
                            invited_by, invited_at, invite_expires_at, activated_at, roles_follow_links)
SELECT ('b4000000-0000-4000-8000-00000000000' || n)::uuid, s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       ('b3000000-0000-4000-8000-00000000000' || n)::uuid, ARRAY[role]::varchar[], 'ACTIVE', NULL, now(), now() + interval '30 days', now(), true
FROM bl_person, bl_society s
ON CONFLICT DO NOTHING;

-- the tenancy of BL-102 starts on the 1st of this month (India), so a bill dated today is visible to the tenant (AC-13.2)
INSERT INTO tenancy (id, society_id, created_at, created_by, updated_at, updated_by, version, flat_id, moved_in_on)
SELECT 'b5000000-0000-4000-8000-000000000001', s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       'b2000000-0000-4000-8000-000000000002', date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata')::date
FROM bl_society s
ON CONFLICT DO NOTHING;

CREATE TEMP TABLE bl_link (n int, flat int, member int, tenancy text, relation text, household text, fam text, prim boolean, moved date);
INSERT INTO bl_link VALUES
  (1, 1, 1, NULL, 'OWNER', 'OWNER', NULL, true, DATE '2018-01-01'),
  (2, 2, 2, NULL, 'OWNER', 'OWNER', NULL, true, DATE '2018-01-01'),
  (3, 2, 3, 'b5000000-0000-4000-8000-000000000001', 'TENANT', 'TENANT', NULL, true,
     date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata')::date),
  (4, 4, 2, NULL, 'OWNER', 'OWNER', NULL, true, DATE '2018-01-01'),
  (5, 4, 4, NULL, 'FAMILY', 'OWNER', 'SPOUSE', false, DATE '2018-01-01');
INSERT INTO flat_link (id, society_id, created_at, created_by, updated_at, updated_by, version, flat_id, member_id, tenancy_id,
                       relation, household, family_relation, is_primary, moved_in_on)
SELECT ('b6000000-0000-4000-8000-00000000000' || n)::uuid, s.id, now(), 'e2e-seed', now(), 'e2e-seed', 0,
       ('b2000000-0000-4000-8000-00000000000' || flat)::uuid, ('b4000000-0000-4000-8000-00000000000' || member)::uuid,
       tenancy::uuid, relation, household, fam, prim, moved
FROM bl_link, bl_society s
ON CONFLICT DO NOTHING;
