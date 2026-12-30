import { sql } from './db';
import type { Person } from './complaint-world';
import { emailOf } from './support';

/**
 * One society with something behind every figure of the dashboard (F-012, section 4.1 of its requirements), and the invented people of its browser
 * tests: a Treasurer, a Committee member and an Owner. Written straight into the test database (never a real one, see `db.ts`), so that dues can be
 * 120 days old. Every day is counted from today in India. `FIGURES` holds what the screens must show, worked out by hand from the rows below.
 */
const ID = (n: number) => `f0120000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const person = (n: number, name: string): Person => ({ mobile: `900000120${n}`, digits: `91900000120${n}`, name, n });
export const TANVI = person(1, 'Tanvi Desai');
export const CHETAN = person(2, 'Chetan Rao');
export const OMKAR = person(3, 'Omkar Sawant');
const MEMBERS = [1, 2, 3].map((n) => `'${ID(n + 10)}'`).join(',');

export const FIGURES = {
  billed: '₹11,253.25', // 7 monthly bills of 1,500.25 and 3 one-time bills of 250.50
  billedMonthly: '₹10,501.75',
  billedOneTime: '₹751.50',
  outstanding: '₹9,252.75', // one monthly bill is paid, 500.25 of another
  received: '₹5,000.50', // 3 payments; a reversed one and one of last month are not in it
  spent: '₹63,450.75',
  difference: '\u2212₹58,450.25',
  waiting: '₹12,500.00',
  categories: { ELECTRICITY: '₹18,450.75', SECURITY: '₹45,000.00' },
  // opening dues of 24 flats, 5 to 120 days overdue; what the bills add is not overdue yet
  bands: { D1_30: '₹2,102.10', D31_60: '₹5,705.70', D61_90: '₹9,309.30', OVER_90: '₹98,87,053.71' },
  overdue: '₹99,04,170.81',
  totalDues: '₹99,13,423.56',
  advances: '₹7,321.09',
  complaints: { open: 2, inProgress: 2, resolved: 1, pastTarget: 2, unassigned: 2 },
  raised: { LIFT: 2, WATER_PLUMBING: 1, PARKING: 1 } as Record<string, number>,
} as const;

export const cleanUp = () =>
  sql(`
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM one_time_charge; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM expense_settings; DELETE FROM stored_file; DELETE FROM expense;
    DELETE FROM complaint_reminder; DELETE FROM complaint_photo; DELETE FROM complaint_entry; DELETE FROM complaint; DELETE FROM complaint_counter;
    -- the server reminds the committee of the complaints past their target while the tests run
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.type LIKE 'COMPLAINT_%'); DELETE FROM notification_request WHERE type LIKE 'COMPLAINT_%';
    DELETE FROM export_attempt; DELETE FROM login_session WHERE member_id IN (${MEMBERS}); DELETE FROM login_code;
    DELETE FROM flat_link WHERE member_id IN (${MEMBERS});
    DELETE FROM flat WHERE wing_id = '${ID(29)}'; DELETE FROM wing WHERE id = '${ID(29)}';
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id IN (${MEMBERS});
    DELETE FROM known_device; DELETE FROM person WHERE id IN (${[1, 2, 3].map((n) => `'${ID(n)}'`).join(',')});
    UPDATE person SET language = 'en' WHERE mobile = '+919000000101';
  `);

const AUDIT = 'created_at, created_by, updated_at, updated_by';
const BY = "now(), 'e2e-f012', now(), 'e2e-f012'";

export function seedReports() {
  cleanUp();
  const member = (p: Person, role: string) => `
    INSERT INTO person (id, ${AUDIT}, version, name, mobile, email, language) VALUES ('${ID(p.n)}', ${BY}, 0, '${p.name}', '+91${p.mobile}', '${emailOf(p.mobile)}', 'en');
    INSERT INTO society_member (id, society_id, ${AUDIT}, version, person_id, roles, status, invited_at, invite_expires_at, activated_at)
    SELECT '${ID(p.n + 10)}', id, ${BY}, 0, '${ID(p.n)}', ARRAY['${role}']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM s;`;
  const flat = (n: number) => `(SELECT id FROM flat WHERE wing_id = '${ID(29)}' AND number = '${n}')`;
  const payment = (n: number, of: number, amount: string, day: string, more = '') => `
    INSERT INTO payment (id, society_id, ${AUDIT}, flat_id, wing_id, flat_label, amount, mode, received_on, receipt_date, financial_year, number_in_year, receipt_number,
      reference, received_from, recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash)
    SELECT '${ID(100 + n)}', s.id, ${BY}, ${flat(of)}, '${ID(29)}', 'RP-${of}', ${amount}, 'UPI', ${day}, ${day}, '2010-11', ${n}, 'R/2010-11/' || lpad('${n}', 6, '0'),
      'UPIREF00000${n}', '${OMKAR.name}', '${ID(11)}', '${TANVI.name}', 'Society', gen_random_uuid(), repeat('0', 64) FROM s, d; ${more}`;
  const expense = (category: string, amount: string, status: string, day = 'd.today') => `
    INSERT INTO expense (id, society_id, ${AUDIT}, expense_date, category, vendor, amount, description, status, entered_by_member_id, entered_at, request_key, request_hash,
      sender_member_id, sent_at, submission_no, cancelled_by_member_id, cancelled_at, cancel_reason)
    SELECT gen_random_uuid(), s.id, ${BY}, ${day}, '${category}', 'Sharma Electricals', ${amount}, 'Bill of the month', '${status}', '${ID(11)}', now(), gen_random_uuid(), repeat('0', 64),
      ${status === 'WAITING_APPROVAL' ? `'${ID(11)}', now(), 1` : 'NULL, NULL, 0'}, ${status === 'CANCELLED' ? `'${ID(11)}', now(), 'Typed in twice'` : 'NULL, NULL, NULL'} FROM s, d;`;
  /** `old`: raised last month and past its target. */
  const complaint = (n: number, category: string, status: string, assigned: boolean, old = false) => {
    const raised = old ? `((d.before + time '12:00') AT TIME ZONE 'Asia/Kolkata')` : 'now()';
    const resolved = status === 'RESOLVED' || status === 'CLOSED';
    return `
    INSERT INTO complaint (id, society_id, ${AUDIT}, number, category, about, title, description, status, closed_how, closed_at, resolved_at, raised_by_member_id, raised_at,
      assignee_member_id, assigned_by_member_id, assigned_at, answer_by, solve_from, solve_by, last_public_at, rating_stars, rated_at, request_key, request_hash)
    SELECT '${ID(200 + n)}', s.id, ${BY}, ${n}, '${category}', 'COMMON_AREA', 'Complaint number ${n}', 'It happened again today.', '${status}',
      ${status === 'CLOSED' ? "'CONFIRMED', now()" : 'NULL, NULL'}, ${resolved ? 'now()' : 'NULL'}, '${ID(13)}', ${raised},
      ${assigned ? `'${ID(12)}', '${ID(12)}', now()` : 'NULL, NULL, NULL'}, ${raised}, ${raised}, ${raised} + interval '${old ? '1 minute' : '7 days'}', now(),
      ${status === 'CLOSED' ? '4, now()' : 'NULL, NULL'}, gen_random_uuid(), repeat('0', 64) FROM s, d;`;
  };
  sql(`
    CREATE TEMP TABLE s AS SELECT m.society_id AS id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+919000000101' LIMIT 1;
    CREATE TEMP TABLE d AS SELECT t AS today, date_trunc('month', t)::date AS first, date_trunc('month', t)::date - 1 AS before FROM (SELECT (now() AT TIME ZONE 'Asia/Kolkata')::date AS t) x;
    ${member(TANVI, 'TREASURER')} ${member(CHETAN, 'COMMITTEE_MEMBER')} ${member(OMKAR, 'OWNER')}
    INSERT INTO wing (id, society_id, ${AUDIT}, code, name) SELECT '${ID(29)}', id, ${BY}, 'RP', 'Report wing' FROM s;
    INSERT INTO flat (id, society_id, ${AUDIT}, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT gen_random_uuid(), s.id, ${BY}, '${ID(29)}', g::text, 1, 'TWO_BHK', 'RESIDENTIAL', 850, true FROM s, generate_series(1, 25) g;
    INSERT INTO flat_link (id, society_id, ${AUDIT}, flat_id, member_id, relation, household, is_primary, moved_in_on)
    SELECT gen_random_uuid(), society_id, ${BY}, id, '${ID(13)}', 'OWNER', 'OWNER', true, DATE '2020-01-01' FROM flat WHERE wing_id = '${ID(29)}';

    INSERT INTO opening_balance (id, society_id, ${AUDIT}, flat_id, kind, amount)
    SELECT gen_random_uuid(), society_id, ${BY}, id, CASE WHEN number = '25' THEN 'ADVANCE' ELSE 'DUES' END,
      CASE number WHEN '24' THEN 9876543.21 WHEN '25' THEN 4321.09 ELSE number::int * 100.10 END FROM flat WHERE wing_id = '${ID(29)}';
    INSERT INTO flat_due (id, society_id, ${AUDIT}, flat_id, kind, opening_balance_id, due_date, charges, outstanding)
    SELECT gen_random_uuid(), o.society_id, ${BY}, o.flat_id, 'OPENING', o.id, d.today - 5 * f.number::int, o.amount, o.amount FROM opening_balance o JOIN flat f ON f.id = o.flat_id, d WHERE o.kind = 'DUES';
    INSERT INTO flat_credit (id, society_id, ${AUDIT}, flat_id, kind, opening_balance_id, received_on, amount, remaining)
    SELECT gen_random_uuid(), o.society_id, ${BY}, o.flat_id, 'OPENING', o.id, d.before, o.amount, o.amount FROM opening_balance o, d WHERE o.kind = 'ADVANCE';

    -- monthly bills of today for flats 1 to 8 (8 is cancelled), one of last month for flat 9 (paid), a one-time charge for flats 1 to 3
    INSERT INTO bill_run (id, society_id, ${AUDIT}, billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)
    SELECT '${ID(50)}'::uuid, s.id, ${BY}, d.first, 'SYSTEM', now(), now(), 'DONE', 8, 12002 FROM s, d
    UNION ALL SELECT '${ID(51)}'::uuid, s.id, ${BY}, date_trunc('month', d.before)::date, 'SYSTEM', now(), now(), 'DONE', 1, 777.77 FROM s, d;
    INSERT INTO one_time_charge (id, society_id, ${AUDIT}, title, category, method, rate, applies_to, charge_date, due_date, flat_count, total, issued_at, issued_by_member_id, request_key, request_hash)
    SELECT '${ID(52)}', s.id, ${BY}, 'Festival fund', 'EVENT', 'FIXED_PER_FLAT', 250.50, 'SELECTED_FLATS', d.today, d.today + 15, 3, 751.50, now(), '${ID(11)}', gen_random_uuid(), repeat('0', 64) FROM s, d;
    CREATE TEMP TABLE b AS
      SELECT g AS n, g AS flat, 'MONTHLY' AS kind, 1500.25 AS total, CASE g WHEN 1 THEN 1500.25 WHEN 2 THEN 500.25 ELSE 0 END AS paid, d.today AS day, '${ID(50)}' AS run FROM d, generate_series(1, 8) g
      UNION ALL SELECT 9, 9, 'MONTHLY', 777.77, 777.77, d.before, '${ID(51)}' FROM d
      UNION ALL SELECT 9 + g, g, 'ONE_TIME', 250.50, 0, d.today, NULL FROM d, generate_series(1, 3) g;
    INSERT INTO bill (id, society_id, ${AUDIT}, kind, bill_run_id, billing_month, one_time_charge_id, title, charge_category, flat_id, wing_id, flat_label, flat_use, area, area_basis,
      financial_year, number_in_year, bill_number, bill_date, due_date, billed_to, total, status, cancel_reason, cancelled_at)
    SELECT ('${ID(0).slice(0, -3)}3' || lpad(b.n::text, 2, '0'))::uuid, f.society_id, ${BY}, b.kind, b.run::uuid, CASE WHEN b.kind = 'MONTHLY' THEN date_trunc('month', b.day)::date END,
      CASE WHEN b.kind = 'ONE_TIME' THEN '${ID(52)}'::uuid END, CASE WHEN b.kind = 'ONE_TIME' THEN 'Festival fund' END, CASE WHEN b.kind = 'ONE_TIME' THEN 'EVENT' END,
      f.id, f.wing_id, 'RP-' || f.number, 'RESIDENTIAL', 850, 'CARPET', '2010-11', b.n, '2010-11/' || lpad(b.n::text, 6, '0'), b.day, b.day + 15, ARRAY['${OMKAR.name}']::varchar[], b.total,
      CASE WHEN b.n = 8 THEN 'CANCELLED' ELSE 'ISSUED' END, CASE WHEN b.n = 8 THEN 'Made by mistake' END, CASE WHEN b.n = 8 THEN now() END
    FROM b JOIN flat f ON f.wing_id = '${ID(29)}' AND f.number = b.flat::text;
    INSERT INTO flat_due (id, society_id, ${AUDIT}, flat_id, kind, bill_id, bill_number, due_date, charges, charges_paid, outstanding, voided_at)
    SELECT gen_random_uuid(), i.society_id, ${BY}, i.flat_id, 'BILL', i.id, i.bill_number, i.due_date, i.total, b.paid, i.total - b.paid, i.cancelled_at
    FROM b JOIN bill i ON i.number_in_year = b.n AND i.wing_id = '${ID(29)}';

    ${payment(1, 1, '1500.25', 'd.today')} ${payment(2, 2, '500.25', 'd.today')} ${payment(3, 25, '3000.00', 'd.today')} ${payment(5, 9, '777.77', 'd.before')}
    ${payment(4, 3, '999.99', 'd.today', `UPDATE payment SET status = 'REVERSED', reversal_kind = 'PAYMENT_FAILED', reversal_reason = 'It came back', reversed_at = now(), reversed_by_member_id = '${ID(11)}' WHERE id = '${ID(104)}';`)}
    INSERT INTO flat_credit (id, society_id, ${AUDIT}, flat_id, kind, payment_id, receipt_number, received_on, amount, remaining)
    SELECT gen_random_uuid(), society_id, ${BY}, flat_id, 'PAYMENT', id, receipt_number, received_on, amount, amount FROM payment WHERE id = '${ID(103)}';

    ${expense('ELECTRICITY', '12000.50', 'RECORDED')} ${expense('ELECTRICITY', '6450.25', 'RECORDED')} ${expense('SECURITY', '45000.00', 'RECORDED')}
    ${expense('WATER', '12500.00', 'WAITING_APPROVAL')} ${expense('WATER', '999.99', 'CANCELLED')} ${expense('LIFT', '5000.00', 'RECORDED', 'd.before')}

    ${complaint(1, 'LIFT', 'OPEN', false)} ${complaint(2, 'LIFT', 'IN_PROGRESS', true)} ${complaint(3, 'WATER_PLUMBING', 'RESOLVED', true)}
    ${complaint(4, 'PARKING', 'CLOSED', false)} ${complaint(5, 'OTHER', 'OPEN', false, true)} ${complaint(6, 'ELECTRICITY', 'IN_PROGRESS', true, true)}
  `);
}
