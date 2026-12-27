import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { APIRequestContext, Page } from '@playwright/test';
import {
  API,
  expect,
  fitsTheWidth,
  knownMailIds,
  logInWithCode,
  newLoginCode,
  SCREENSHOTS_F003,
  shot,
  test,
} from './support';
import { clearLoginLimits, sql } from './db';

/**
 * F-003 slices 0 and A, the Tester's own browser checks (structure-tester.spec.ts), written from the requirements:
 * every role against the new screens, the other society, names with hidden characters in the forms, and the phone width
 * (390 px) of every new list and form. Invented people from seed-qa-roles.sql (Treasurer 00301, Committee 00302, Tenant
 * 00303, the second society "Blue Hills" with admin 00401 and owner 00402) and the resident of seed-resident.sql (00102).
 * The test makes its own wings and flats through the API and removes them at the end. Its screenshots are
 * `T-*` in the F-003 screenshots folder.
 */
const ADMIN = { mobile: '9000000101', digits: '919000000101' };
const TREASURER = { mobile: '9000000301', digits: '919000000301' };
const COMMITTEE = { mobile: '9000000302', digits: '919000000302' };
const TENANT = { mobile: '9000000303', digits: '919000000303' };
const BLUE_ADMIN = { mobile: '9000000401', digits: '919000000401' };
const LONG_CODE = 'WING0123456'.slice(0, 10); // 10 characters, the longest wing code

/** Also the ten codes an hour of one mailbox (F-025 AC-2.5): the admin logs in in every test of this file. */
const forgetCodes = clearLoginLimits;

async function startSession(page: Page, request: APIRequestContext, who: { mobile: string; digits: string }) {
  forgetCodes();
  await page.goto('/login');
  await logInWithCode(page, request, who);
  const cont = page.getByRole('button', { name: 'Continue' });
  const greeting = page.getByTestId('greeting');
  await expect(greeting.or(cont)).toBeVisible();
  if (await cont.isVisible()) await cont.click();
  await expect(greeting).toBeVisible();
}

async function apiToken(request: APIRequestContext, who: { mobile: string; digits: string }): Promise<string> {
  forgetCodes();
  const known = await knownMailIds(request, who.digits);
  const otp = await request.post(`${API}/api/v1/auth/otp`, { data: { mobile: who.mobile } });
  expect(otp.status()).toBe(202);
  const { codeRequestId } = (await otp.json()) as { codeRequestId: string };
  const code = await newLoginCode(request, who.digits, known);
  const login = await request.post(`${API}/api/v1/auth/login`, {
    data: { codeRequestId, mobile: who.mobile, code, client: 'MOBILE' },
  });
  expect(login.status()).toBe(200);
  return ((await login.json()) as { accessToken: string }).accessToken;
}

const cleanup = () =>
  sql(`DELETE FROM flat WHERE wing_id IN (SELECT id FROM wing WHERE code IN ('TQA', '${LONG_CODE}'));
       DELETE FROM wing WHERE code IN ('TQA', '${LONG_CODE}');
       UPDATE society SET pan = NULL, gstin = NULL, address_line1 = NULL, city = NULL, state_code = NULL, pin_code = NULL
        WHERE name <> 'Blue Hills Society';`);

let flatId = '';

test.beforeAll(async ({ playwright }) => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-roles.sql'), 'utf8'));
  cleanup();
  // the first admin is Invited after the reset of global-setup and has no right yet: pass the welcome step by SQL
  sql(
    `UPDATE society_member SET status = 'ACTIVE', activated_at = now() WHERE person_id IN (SELECT id FROM person WHERE mobile = '+919000000101');`,
  );
  const request = await playwright.request.newContext();
  const token = await apiToken(request, ADMIN);
  const h = { Authorization: `Bearer ${token}` };
  const societyResponse = await request.get(`${API}/api/v1/society`, { headers: h });
  expect(societyResponse.status(), await societyResponse.text()).toBe(200);
  const society = await societyResponse.json();
  const saved = await request.put(`${API}/api/v1/society`, {
    headers: h,
    data: {
      name: society.name,
      addressLine1: '12 Lake Road, a long address line that goes on and on so that a phone has to wrap it somewhere',
      city: 'Pune',
      stateCode: 'MH',
      pinCode: '411001',
      pan: 'ABCDE1234F',
      gstin: '27ABCDE1234F1Z5',
      areaBasis: 'CARPET',
      version: society.version,
    },
  });
  expect(saved.status(), await saved.text()).toBe(200);
  const wing = await request.post(`${API}/api/v1/wings`, { headers: h, data: { code: 'TQA', name: 'Tester wing' } });
  const wingId = (await wing.json()).id as string;
  await request.post(`${API}/api/v1/wings`, { headers: h, data: { code: LONG_CODE, name: 'x'.repeat(50) } });
  const longWing = await (await request.get(`${API}/api/v1/wings?size=50`, { headers: h })).json();
  const longId = (longWing.items as { code: string; id: string }[]).find((w) => w.code === LONG_CODE)!.id;
  const flat = await request.post(`${API}/api/v1/flats`, {
    headers: h,
    data: { wingId, number: '101', floor: 1, type: 'TWO_BHK', use: 'RESIDENTIAL', area: '850.5', ownerLivesHere: true },
  });
  expect(flat.status()).toBe(201);
  flatId = (await flat.json()).id;
  await request.post(`${API}/api/v1/flats`, {
    headers: h,
    data: {
      wingId: longId,
      number: '0123456789',
      floor: 0,
      type: 'FIVE_BHK_PLUS',
      use: 'RESIDENTIAL',
      area: '99999.99',
      shareCertificateNo: 's'.repeat(30),
      ownerLivesHere: true,
    },
  });
  await request.dispose();
});
test.afterAll(() => {
  cleanup();
  sql(readFileSync(path.resolve(import.meta.dirname, 'reset.sql'), 'utf8')); // the admin is Invited again, as the other specs expect
});

test('Treasurer and Committee member see the structure and cannot change it; PAN and GSTIN by role', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  await startSession(page, request, TREASURER);
  const nav = page.getByRole('navigation');
  for (const name of ['Wings', 'Flats', 'Society profile']) await expect(nav.getByRole('link', { name })).toBeVisible();
  await page.goto('/society');
  await expect(page.getByTestId('society-name').first()).toBeVisible();
  await expect(page.getByText('ABCDE1234F').first()).toBeVisible();
  await expect(page.getByText('27ABCDE1234F1Z5').first()).toBeVisible();
  await expect(page.getByRole('button', { name: 'Edit profile' })).toHaveCount(0);
  await page.goto('/wings');
  await expect(page.getByRole('cell', { name: 'Tester wing' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Add wing' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Edit TQA' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Delete TQA' })).toHaveCount(0);
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat TQA-101' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Add flat' })).toHaveCount(0);
  await page.getByRole('link', { name: 'Open flat TQA-101' }).click();
  await expect(page.getByTestId('flat-label')).toHaveText('Flat TQA-101');
  await expect(page.getByRole('link', { name: 'Edit flat' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Delete flat' })).toHaveCount(0);
  await page.goto('/flats/new');
  await expect(page.getByRole('button', { name: 'Save flat' })).toHaveCount(0);
  await shot(page, 'T-treasurer-flats-new-address', SCREENSHOTS_F003);
  await page.context().clearCookies();
  await page.evaluate(() => localStorage.clear());

  await startSession(page, request, COMMITTEE);
  await page.goto('/society');
  await expect(page.getByTestId('society-name').first()).toBeVisible();
  await expect(page.getByText('12 Lake Road').first()).toBeVisible();
  await expect(page.getByText('ABCDE1234F').first()).toHaveCount(0);
  await expect(page.getByText('27ABCDE1234F1Z5').first()).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Edit profile' })).toHaveCount(0);
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat TQA-101' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Add flat' })).toHaveCount(0);
  await shot(page, 'T-committee-society', SCREENSHOTS_F003);
});

test('Tenant, Resident and the admin of the other society: no wings or flats of society A', async ({
  page,
  request,
}) => {
  test.setTimeout(180_000);
  // direct API calls first: a resident gets 403, society B gets 404 for the id of a flat of society A
  const tenantToken = await apiToken(request, TENANT);
  for (const url of ['/api/v1/wings', '/api/v1/flats', `/api/v1/flats/${flatId}`]) {
    const r = await request.get(`${API}${url}`, { headers: { Authorization: `Bearer ${tenantToken}` } });
    expect(r.status(), url).toBe(403);
  }
  const blueToken = await apiToken(request, BLUE_ADMIN);
  const blueFlat = await request.get(`${API}/api/v1/flats/${flatId}`, {
    headers: { Authorization: `Bearer ${blueToken}` },
  });
  expect(blueFlat.status()).toBe(404);
  const blueList = await (
    await request.get(`${API}/api/v1/flats`, { headers: { Authorization: `Bearer ${blueToken}` } })
  ).json();
  expect(blueList.items).toHaveLength(0);

  await startSession(page, request, TENANT);
  const nav = page.getByRole('navigation');
  await expect(nav.getByRole('link', { name: 'Wings' })).toHaveCount(0);
  await expect(nav.getByRole('link', { name: 'Flats' })).toHaveCount(0);
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat TQA-101' })).toHaveCount(0);
  await expect(page.getByRole('heading').first()).toBeVisible();
  await shot(page, 'T-tenant-flats-address', SCREENSHOTS_F003);
  await page.goto(`/flats/${flatId}`);
  await expect(page.getByText('TQA-101')).toHaveCount(0);
  await page.goto('/wings');
  await expect(page.getByText('Tester wing')).toHaveCount(0);
  await page.goto('/society');
  await expect(page.getByTestId('society-name').first()).toBeVisible(); // everyone may view the profile
  await expect(page.getByText('ABCDE1234F').first()).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Edit profile' })).toHaveCount(0);
  await page.context().clearCookies();
  await page.evaluate(() => localStorage.clear());

  await startSession(page, request, BLUE_ADMIN);
  await page.goto('/society');
  await expect(page.getByTestId('society-name').first()).toHaveText('Blue Hills Society');
  await expect(page.getByText('12 Lake Road').first()).toHaveCount(0);
  await page.goto('/wings');
  await expect(page.getByText('No wings yet.')).toBeVisible();
  await expect(page.getByText('Tester wing')).toHaveCount(0);
  await page.goto('/flats');
  await expect(page.getByRole('heading', { name: 'Flats' })).toBeVisible();
  await expect(page.getByRole('link', { name: /Open flat/ })).toHaveCount(0);
  await page.goto(`/flats/${flatId}`);
  await expect(page.getByText('TQA-101')).toHaveCount(0);
  await shot(page, 'T-society-b-flat-of-a', SCREENSHOTS_F003);
});

test('Admin: names with hidden characters are refused in the forms; Devanagari joiners are accepted', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  await startSession(page, request, ADMIN);
  const text = 'This text contains characters that are not allowed';
  await page.goto('/people/invite');
  await page.getByLabel('Name').fill('Asha​Patil');
  await page.getByLabel('Mobile number').fill('9000000501');
  await page.getByLabel('E-mail address').fill('u9000000501@example.in');
  await page.getByRole('checkbox', { name: 'Committee member' }).check();
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByText(text)).toBeVisible();
  await page.getByLabel('Name').fill('‏Asha Patil');
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByText(text)).toBeVisible();
  await shot(page, 'T-invite-hidden-character', SCREENSHOTS_F003);
  await page.goto('/wings');
  await page.getByRole('button', { name: 'Add wing' }).click();
  await page.getByLabel('Wing code').fill('TQB');
  await page.getByLabel('Wing name (optional)').fill('North‮Wing');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(text)).toBeVisible();
  await page.getByLabel('Wing name (optional)').fill('क्‍ष wing'); // क्‍ष wing: ZWJ between Devanagari letters
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('cell', { name: 'क्‍ष wing' })).toBeVisible();
  await page.getByRole('button', { name: 'Delete TQB' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Delete wing' }).click();
  await expect(page.getByRole('button', { name: 'Delete TQB' })).toHaveCount(0);
  await page.goto('/society');
  await page.getByRole('button', { name: 'Edit profile' }).click();
  await page.getByLabel('City').fill('Pu​ne');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(text)).toBeVisible();
});

test('Admin at 390 px: wings, flats, one flat, the forms and the profile fit the phone; labels stay in one piece', async ({
  page,
  request,
}) => {
  test.setTimeout(180_000);
  await startSession(page, request, ADMIN);
  await page.setViewportSize({ width: 390, height: 844 });
  for (const [route, name] of [
    ['/society', 'T-390-society'],
    ['/wings', 'T-390-wings'],
    ['/flats', 'T-390-flats'],
    ['/flats/new', 'T-390-flat-new'],
    [`/flats/${flatId}`, 'T-390-flat'],
    [`/flats/${flatId}/edit`, 'T-390-flat-edit'],
  ] as const) {
    await page.goto(route);
    await expect(page.getByRole('heading').first()).toBeVisible();
    await page.waitForLoadState('networkidle');
    expect(await fitsTheWidth(page), route).toBe(true);
    await shot(page, name, SCREENSHOTS_F003);
    await page.setViewportSize({ width: 390, height: 844 });
  }
  // the label of a flat is one piece of text: it must not break at the hyphen in the lists and details
  await page.goto('/flats');
  for (const label of ['TQA-101', `${LONG_CODE}-0123456789`]) {
    const link = page.getByRole('link', { name: `Open flat ${label}` });
    await expect(link).toBeVisible();
    const lines = await link.evaluate((el) => {
      const range = document.createRange();
      range.selectNodeContents(el);
      return new Set(Array.from(range.getClientRects()).map((r) => Math.round(r.top))).size;
    });
    expect.soft(lines, `label ${label} is on ${lines} lines`).toBe(1);
  }
  await page.goto('/wings');
  await expect(
    page
      .getByRole('cell')
      .filter({ hasText: new RegExp(`^${LONG_CODE}`) })
      .first(),
  ).toBeVisible(); // on a phone the cell also holds the stacked counts (F-003/BUG-3)
  const codeLines = await page
    .getByRole('cell')
    .filter({ hasText: /^TQA/ })
    .first()
    .evaluate((el) => {
      const range = document.createRange();
      range.selectNodeContents(el.firstChild ?? el); // the code itself, not the stacked counts under it
      return new Set(Array.from(range.getClientRects()).map((r) => Math.round(r.top))).size;
    });
  expect.soft(codeLines, 'a three letter wing code is on one line').toBe(1);
});
