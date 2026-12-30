-- seed.sh runs this once per range of numbers (:first to :last) with the roles (:role, with commas). The ids are made from the number, so a second run adds nothing.
INSERT INTO society (id, created_at, created_by, updated_at, updated_by, version, name)
VALUES ('10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, 'Load Test Society')
ON CONFLICT DO NOTHING;
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
SELECT ('10ad0001-0000-4000-8000-00' || n)::uuid, now(), 'load-test', now(), 'load-test', 0, 'Load Person ' || n, '+91' || n, 'u' || n || '@example.in', 'en'
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status,
                            invited_at, invite_expires_at, activated_at, first_login_at)
SELECT ('10ad0002-0000-4000-8000-00' || n)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0,
       ('10ad0001-0000-4000-8000-00' || n)::uuid, string_to_array(:'role', ',')::varchar[], 'ACTIVE', now(), now() + interval '30 days', now(), now()
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;

-- an owner gets a flat of his own (its number is the mobile number) and lives in it: only a resident with a current flat may upload for a complaint
SELECT :'role' = 'OWNER' AS owner \gset
\if :owner
INSERT INTO wing (id, society_id, created_at, created_by, updated_at, updated_by, version, code)
VALUES ('10ad0003-0000-4000-8000-000000000000', '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, 'L')
ON CONFLICT DO NOTHING;
INSERT INTO flat (id, society_id, created_at, created_by, updated_at, updated_by, version, wing_id, number, floor, type, use, area)
SELECT ('10ad0004-0000-4000-8000-00' || n)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0,
       '10ad0003-0000-4000-8000-000000000000', n, 1, 'TWO_BHK', 'RESIDENTIAL', 650
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;
INSERT INTO flat_link (id, society_id, created_at, created_by, updated_at, updated_by, version, flat_id, member_id, relation, household,
                       is_primary, moved_in_on)
SELECT ('10ad0005-0000-4000-8000-00' || n)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0,
       ('10ad0004-0000-4000-8000-00' || n)::uuid, ('10ad0002-0000-4000-8000-00' || n)::uuid, 'OWNER', 'OWNER', true, current_date
FROM generate_series(:first, :last) AS n
ON CONFLICT DO NOTHING;
\endif

-- F-012 AC-11.10: the largest files the server makes. 10,000 flats with dues (wing E1: 2,000, the most a PDF takes), each with an owner of his own with a long
-- name in Devanagari; 50,000 payments of the last 365 days and 20,000 expenses of the last financial year, with long texts. Every row has a fixed id.
SELECT :'role' LIKE 'TREASURER%' AS exports \gset
\if :exports
INSERT INTO wing (id, society_id, created_at, created_by, updated_at, updated_by, version, code)
SELECT ('10ad0003-0000-4000-8000-00000000000' || n)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, 'E' || n FROM generate_series(1, 2) n
ON CONFLICT DO NOTHING;
CREATE TEMP TABLE e AS SELECT n, lpad(n::text, 12, '0') AS id, 1 + (n > 2000)::int AS wing FROM generate_series(1, 10000) n;
INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
SELECT ('10ad0101-0000-4000-8000-' || id)::uuid, now(), 'load-test', now(), 'load-test', 0, 'वेंकटसुब्रमण्यन लक्ष्मीनारायणन कृष्णमूर्ती शास्त्री ' || n, '+9181' || lpad(n::text, 8, '0'), 'u81' || lpad(n::text, 8, '0') || '@example.in', 'en' FROM e
ON CONFLICT DO NOTHING;
INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status, invited_at, invite_expires_at, activated_at)
SELECT ('10ad0102-0000-4000-8000-' || id)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, ('10ad0101-0000-4000-8000-' || id)::uuid,
       ARRAY['OWNER']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM e
ON CONFLICT DO NOTHING;
INSERT INTO flat (id, society_id, created_at, created_by, updated_at, updated_by, version, wing_id, number, floor, type, use, area)
SELECT ('10ad0104-0000-4000-8000-' || id)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0,
       ('10ad0003-0000-4000-8000-00000000000' || wing)::uuid, n::text, 1, 'TWO_BHK', 'RESIDENTIAL', 650 FROM e
ON CONFLICT DO NOTHING;
INSERT INTO flat_link (id, society_id, created_at, created_by, updated_at, updated_by, version, flat_id, member_id, relation, household, is_primary, moved_in_on)
SELECT ('10ad0105-0000-4000-8000-' || id)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', 0, ('10ad0104-0000-4000-8000-' || id)::uuid,
       ('10ad0102-0000-4000-8000-' || id)::uuid, 'OWNER', 'OWNER', true, current_date FROM e
ON CONFLICT DO NOTHING;
INSERT INTO opening_balance (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, amount)
SELECT ('10ad0106-0000-4000-8000-' || id)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', ('10ad0104-0000-4000-8000-' || id)::uuid, 'DUES', n * 777.13 FROM e
ON CONFLICT DO NOTHING;
INSERT INTO flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, opening_balance_id, due_date, charges, outstanding)
SELECT ('10ad0107-0000-4000-8000-' || id)::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', ('10ad0104-0000-4000-8000-' || id)::uuid, 'OPENING',
       ('10ad0106-0000-4000-8000-' || id)::uuid, current_date - 1 - n % 120, n * 777.13, n * 777.13 FROM e
ON CONFLICT DO NOTHING;
INSERT INTO payment (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, wing_id, flat_label, amount, mode, received_on, receipt_date, financial_year, number_in_year,
                     receipt_number, cheque_number, cheque_date, bank_name, received_from, remark, recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash)
SELECT ('10ad0108-0000-4000-8000-' || lpad(i::text, 12, '0'))::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test', ('10ad0104-0000-4000-8000-' || e.id)::uuid,
       ('10ad0003-0000-4000-8000-00000000000' || e.wing)::uuid, 'E' || e.wing || '-' || e.n, 1000 + i % 977 + (i % 100) / 100.0, 'CHEQUE', d, d, '2010-11', i, 'R/2010-11/' || lpad(i::text, 6, '0'),
       lpad((i % 999999)::text, 6, '0'), d, 'State Bank of India, Shivaji Nagar Branch', 'Venkatasubramanian Lakshminarayanan of the third floor',
       'Paid in the office, ' || md5(i::text) || md5((i + 1)::text), ('10ad0002-0000-4000-8000-00' || :first)::uuid, 'Load Person', 'Load Test Society', gen_random_uuid(), repeat('0', 64)
FROM (SELECT i, current_date - i % 365 AS d FROM generate_series(1, 50000) i) p JOIN e ON e.n = 1 + i % 10000
ON CONFLICT DO NOTHING;
INSERT INTO expense (id, society_id, created_at, created_by, updated_at, updated_by, expense_date, category, vendor, amount, description, bill_number, payment_mode, payment_reference,
                     status, entered_by_member_id, entered_at, request_key, request_hash)
SELECT ('10ad0109-0000-4000-8000-' || lpad(i::text, 12, '0'))::uuid, '10ad0000-0000-4000-8000-000000000000', now(), 'load-test', now(), 'load-test',
       (date_trunc('year', current_date - interval '3 months') - interval '9 months')::date + i % 365, (array['ELECTRICITY', 'WATER', 'SECURITY', 'LIFT', 'AUDIT_LEGAL_PROFESSIONAL'])[1 + i % 5],
       'Sharma Electricals and Sons, Shivaji Nagar', 100 + i % 977 + (i % 100) / 100.0, 'Pump motor rewinding ' || md5(i::text) || md5((i + 1)::text), 'SE/2026/' || i, 'CHEQUE', '1' || i,
       'RECORDED', ('10ad0002-0000-4000-8000-00' || :first)::uuid, now(), gen_random_uuid(), repeat('0', 64) FROM generate_series(1, 20000) i
ON CONFLICT DO NOTHING;
ANALYZE;
\endif
