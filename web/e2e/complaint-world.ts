import type { Browser, Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { sql } from './db';
import { API, emailOf, expect, logIn } from './support';

/**
 * The invented people of the browser tests of F-009: one flat with two owners who do not see each other's complaints, a Committee member, and a
 * Committee member who lives here too. `cleanUp` empties the complaints of the test database (never a real one, see `db.ts`).
 */
const ID = (n: number) => `f0090000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const person = (n: number, name: string) => ({ mobile: `900000090${n}`, digits: `91900000090${n}`, name, n });
export const MEERA = person(1, 'Meera Joshi');
export const SANJAY = person(2, 'Sanjay Joshi');
export const DEEPA = person(3, 'Deepa Nair');
export const FARID = person(4, 'Farid Khan');
export type Person = typeof MEERA;
export const FLAT = 'CW-101';
/** A text key that was not translated. */
export const RAW =
  /\b(complaints|complaintCategory|complaintStatus|complaintClosed|files|menu|validation|errors|common|notifications|households)\.[a-zA-Z.]+\b/;

const MEMBERS = [1, 2, 3, 4].map((n) => `'${ID(n + 10)}'`).join(',');

export const cleanUp = () =>
  sql(`
    DELETE FROM complaint_reminder;
    DELETE FROM complaint_photo;
    DELETE FROM complaint_entry;
    DELETE FROM complaint;
    DELETE FROM complaint_counter;
    DELETE FROM stored_file WHERE purpose = 'COMPLAINT_PHOTO';
    DELETE FROM upload_attempt;
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.type LIKE 'COMPLAINT_%');
    DELETE FROM notification_request WHERE type LIKE 'COMPLAINT_%';
    DELETE FROM login_session WHERE member_id IN (${MEMBERS});
    DELETE FROM login_code;
    DELETE FROM flat_link WHERE member_id IN (${MEMBERS});
    DELETE FROM flat WHERE id IN ('${ID(30)}', '${ID(31)}');
    DELETE FROM wing WHERE id = '${ID(29)}';
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id IN (${MEMBERS});
    DELETE FROM known_device; DELETE FROM person WHERE id IN (${[1, 2, 3, 4].map((n) => `'${ID(n)}'`).join(',')});
  `);

const AUDITED = "now(), 'e2e-f009', now(), 'e2e-f009', 0";
const COLUMNS = 'created_at, created_by, updated_at, updated_by, version';

export function seedPeople() {
  cleanUp();
  const member = (p: Person, ...roles: string[]) => `
    INSERT INTO person (id, ${COLUMNS}, name, mobile, email, language) VALUES ('${ID(p.n)}', ${AUDITED}, '${p.name}', '+91${p.mobile}', '${emailOf(p.mobile)}', 'en');
    INSERT INTO society_member (id, society_id, ${COLUMNS}, person_id, roles, status, invited_at, invite_expires_at, activated_at)
    SELECT '${ID(p.n + 10)}', id, ${AUDITED}, '${ID(p.n)}', ARRAY[${roles.map((r) => `'${r}'`).join(',')}]::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM s;`;
  const flat = (n: number, number: string) => `
    INSERT INTO flat (id, society_id, ${COLUMNS}, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT '${ID(n)}', id, ${AUDITED}, '${ID(29)}', '${number}', 1, 'TWO_BHK', 'RESIDENTIAL', 850, true FROM s;`;
  const owner = (p: Person, flatId: number, primary: boolean) => `
    INSERT INTO flat_link (id, society_id, ${COLUMNS}, flat_id, member_id, relation, household, is_primary, moved_in_on)
    SELECT '${ID(p.n + 20)}', id, ${AUDITED}, '${ID(flatId)}', '${ID(p.n + 10)}', 'OWNER', 'OWNER', ${primary}, DATE '2024-01-01' FROM s;`;
  sql(`
    CREATE TEMP TABLE s AS SELECT m.society_id AS id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+919000000101' LIMIT 1;
    INSERT INTO wing (id, society_id, ${COLUMNS}, code, name) SELECT '${ID(29)}', id, ${AUDITED}, 'CW', 'Complaint wing' FROM s;
    ${flat(30, '101')} ${flat(31, '102')}
    ${member(MEERA, 'OWNER')} ${member(SANJAY, 'OWNER')} ${member(DEEPA, 'COMMITTEE_MEMBER')} ${member(FARID, 'COMMITTEE_MEMBER', 'OWNER')}
    ${owner(MEERA, 30, true)} ${owner(SANJAY, 30, false)} ${owner(FARID, 31, true)}
  `);
}

/** The login each window sent with its last request. */
const logins = new Map<Page, string>();

/** What must never happen in any window: a dialog of the browser (something that a person typed was run), an error of the page, a CSP violation. */
export const problems: string[] = [];

/** A window of this person. `hosts` collects every address the browser asked. */
export async function open(
  browser: Browser,
  request: Parameters<typeof logIn>[1],
  who: Person,
  hosts = new Set<string>(),
) {
  const page = await logIn(browser, request, who);
  watchPage(page, hosts);
  await page.reload();
  await expect(page.getByTestId('greeting')).toBeVisible();
  return page;
}

export function watchPage(page: Page, hosts = new Set<string>()) {
  page.setDefaultTimeout(30_000);
  page.on('request', (r) => {
    if (/^(https?|wss?):/.test(r.url())) hosts.add(new URL(r.url()).origin);
    const login = r.headers().authorization;
    if (login) logins.set(page, login);
  });
  page.on('dialog', (d) => {
    problems.push(`dialog: ${d.message()}`);
    void d.dismiss();
  });
  page.on('pageerror', (e) => problems.push(`pageerror: ${e.message}`));
  page.on('console', (m) => {
    if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) problems.push(m.text());
  });
}

/** Asks the server with the present login of this window. */
export async function ask(page: Page, method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, data?: object) {
  return page.request.fetch(`${API}/api/v1${path}`, {
    method,
    headers: { Authorization: logins.get(page)!, ...(method === 'GET' ? {} : { 'Idempotency-Key': randomUUID() }) },
    ...(data ? { data } : {}),
  });
}

/** The same, for a step that has to work. */
export async function act(page: Page, method: 'POST' | 'PUT', path: string, data: object) {
  const answer = await ask(page, method, path, data);
  expect(answer.ok(), `${method} ${path}: ${answer.status()} ${await answer.text()}`).toBe(true);
  return (await answer.json()) as { id: string; stateVersion: number; statusVersion: number };
}

export const inDialog = (page: Page, name: string) =>
  page.getByRole('alertdialog').getByRole('button', { name, exact: true }).click();
