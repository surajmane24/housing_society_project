import type { Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { MONTH } from './billing-world';
import { act, watchPage } from './complaint-world';
import { sql } from './db';
import { emailOf } from './support';
import { changeWorkbook } from './xlsx';

/**
 * The made-up society of the sample statement (F-012.1, `samples/README.md`): flats A-301, A-302 and B-302, each with its owner and a bill of
 * 3,500.00. Everything is invented. `cleanUpStatements` leaves no flat, no bill and no statement behind in the test database.
 */
const ID = (kind: number, n: number) => `f0121000-0000-4000-8000-${String(kind * 100 + n).padStart(12, '0')}`;
const FLATS = [
  { label: 'A-301', wing: 1, number: '301', owner: 'Vijay Kulkarni' },
  { label: 'A-302', wing: 1, number: '302', owner: 'Leela Menon' },
  { label: 'B-302', wing: 2, number: '302', owner: 'Raju Patil' },
] as const;
const mobile = (n: number) => `900000076${n + 1}`;
const PEOPLE = FLATS.map((_, n) => `'+91${mobile(n)}'`).join(',');
export const ACCOUNT = { name: 'Current account', last4: '4321' };
export const flatId = (label: string) =>
  ID(
    2,
    FLATS.findIndex((f) => f.label === label),
  );
export const billOf = (label: string) => sql(`SELECT bill_number FROM bill WHERE flat_id = '${flatId(label)}'`);

/** Day 1 of the sample is 14 days ago: its 12 days lie in the past, and a test of next year reads dates that are still allowed. */
export function sampleDay(day: number): string {
  const date = new Date(Date.now() + 5.5 * 3_600_000);
  date.setUTCDate(date.getUTCDate() - 15 + day);
  return date.toISOString().slice(0, 10);
}
const inFile = (iso: string) => iso.split('-').reverse().join('/');
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
/** A day of the sample as the app writes it: `03-Dec-2026`. */
export function shownDay(day: number): string {
  const [year, month, date] = sampleDay(day).split('-');
  return `${date}-${MONTHS[Number(month) - 1]}-${year}`;
}

/** The sample of the repository with the days moved and the real number of the bill of A-301 in line 10. */
export function sampleFile(type: 'csv' | 'xlsx', change: (text: string) => string = (text) => text): Buffer {
  const file = readFileSync(
    path.resolve(import.meta.dirname, `../../packages/shared/test-fixtures/bank-statement/made-up-statement.${type}`),
  );
  const moved = (text: string) =>
    change(
      text
        .replace(/(\d{2})\/12\/2026/g, (_, day: string) => inFile(sampleDay(Number(day))))
        .replaceAll('2026-27/000123', billOf('A-301')),
    );
  return type === 'csv' ? Buffer.from(moved(file.toString('utf8')), 'utf8') : changeWorkbook(file, moved);
}

export const cleanUpStatements = () =>
  sql(`
    DELETE FROM remembered_payer; DELETE FROM statement_line_part; DELETE FROM statement_line; DELETE FROM statement_record_run; DELETE FROM bank_statement; DELETE FROM bank_account;
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_late_fee; DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM delivery_attempt; DELETE FROM delivery; DELETE FROM inbox_item; DELETE FROM notification; DELETE FROM notification_request;
    DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM refresh_token; DELETE FROM login_session; DELETE FROM login_code; DELETE FROM action_attempt;
    DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile IN (${PEOPLE}));
    DELETE FROM known_device; DELETE FROM person WHERE mobile IN (${PEOPLE});
  `);

const ABOUT = `created_at, created_by, updated_at, updated_by, version`;
const SEED = `now(), 'e2e-seed', now(), 'e2e-seed', 0`;
const SOCIETY = '(SELECT id FROM society ORDER BY created_at LIMIT 1)';

/** Wings, flats and owners. Before the login. */
export function seedStatementFlats() {
  cleanUpStatements();
  sql(
    [
      ...['A', 'B'].map(
        (code, i) =>
          `INSERT INTO wing (id, society_id, ${ABOUT}, code, name) VALUES ('${ID(1, i + 1)}', ${SOCIETY}, ${SEED}, '${code}', 'Wing ${code}');`,
      ),
      ...FLATS.map(
        (f, n) => `
        INSERT INTO flat (id, society_id, ${ABOUT}, wing_id, number, floor, type, use, area, owner_lives_here)
          VALUES ('${ID(2, n)}', ${SOCIETY}, ${SEED}, '${ID(1, f.wing)}', '${f.number}', 3, 'TWO_BHK', 'RESIDENTIAL', 850.00, true);
        INSERT INTO person (id, ${ABOUT}, name, mobile, email, language)
          VALUES ('${ID(3, n)}', ${SEED}, '${f.owner}', '+91${mobile(n)}', '${emailOf(mobile(n))}', 'en');
        INSERT INTO society_member (id, society_id, ${ABOUT}, person_id, roles, status, invited_at, invite_expires_at, activated_at, roles_follow_links)
          VALUES ('${ID(4, n)}', ${SOCIETY}, ${SEED}, '${ID(3, n)}', ARRAY['OWNER']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now(), true);
        INSERT INTO flat_link (id, society_id, ${ABOUT}, flat_id, member_id, relation, household, is_primary, moved_in_on)
          VALUES ('${ID(5, n)}', ${SOCIETY}, ${SEED}, '${ID(2, n)}', '${ID(4, n)}', 'OWNER', 'OWNER', true, DATE '2018-01-01');`,
      ),
    ].join('\n'),
  );
}

/** A bill of 3,500.00 for each flat, and the bank account. Needs a page with a logged-in admin. */
export async function seedStatementBills(page: Page) {
  watchPage(page);
  const asked = page.waitForRequest((r) => Boolean(r.headers().authorization));
  await page.reload();
  await asked;
  await act(page, 'PUT', '/billing-settings', {
    autoBilling: false,
    firstBillingMonth: MONTH,
    billDay: 1,
    dueDays: 15,
    billNote: null,
    version: null,
  });
  await act(page, 'POST', '/charge-heads', {
    name: 'Maintenance',
    description: null,
    method: 'FIXED_PER_FLAT',
    appliesTo: 'ALL_FLATS',
    displayOrder: 1,
    rate: { residentialRate: '3500.00', commercialRate: '3500.00', unitRate: null },
  });
  await act(page, 'POST', '/bill-runs', { month: MONTH });
  return (await act(page, 'POST', '/bank-accounts', ACCOUNT)).id;
}
