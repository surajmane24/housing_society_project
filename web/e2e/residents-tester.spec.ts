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
 * F-003 slice B, the Tester's own browser checks (residents-tester.spec.ts), written from the requirements: the end of access
 * on the last move-out as the person sees it (BR-11), the transfer screen's access-loss list, how dates are entered with two
 * browser languages, the phone width of every new screen, the upgrade screen with unusual old labels, and what a resident
 * can open. Invented people: QA Person 201 to 206 (global-setup), admin 00101. The test makes its own wing "TB" through the
 * API and removes everything again. Its screenshots are `T-B-*`.
 */
const ADMIN = { mobile: '9000000101', digits: '919000000101' };
const qa = (n: number) => ({
  mobile: `9000000${200 + n}`,
  digits: `919000000${200 + n}`,
  memberId: `22222222-2222-4222-8222-2222222222${String(n).padStart(2, '0')}`,
});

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

async function apiLogin(request: APIRequestContext, who: { mobile: string; digits: string }) {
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
  return (await login.json()) as { accessToken: string; refreshToken: string };
}

const cleanup = () =>
  sql(`
    DELETE FROM flat_link; DELETE FROM tenancy;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile = '+919000000601');
    DELETE FROM known_device; DELETE FROM person WHERE mobile = '+919000000601';
    DELETE FROM flat WHERE wing_id IN (SELECT id FROM wing WHERE code = 'TB');
    DELETE FROM wing WHERE code = 'TB';
    UPDATE society_member SET status = 'ACTIVE', roles = ARRAY['OWNER']::varchar[], roles_follow_links = false,
           flat_label = 'C-20' || right(person_id::text, 1)
     WHERE id::text LIKE '22222222-2222-4222-8222-2222222222%' AND id::text <> '22222222-2222-4222-8222-222222222102';
    UPDATE society_member SET status = 'ACTIVE' WHERE person_id IN (SELECT id FROM person WHERE mobile = '+919000000101');
    DELETE FROM login_code; DELETE FROM login_failure;
  `);

let h: Record<string, string> = {};
let flat1 = '';
let flat2 = '';
let flat3 = '';
let tenancy1 = '';

async function call(request: APIRequestContext, method: 'get' | 'post' | 'put', url: string, data?: unknown) {
  const response = await request[method](`${API}/api/v1${url}`, {
    headers: h,
    ...(data === undefined ? {} : { data }),
  });
  expect(response.status(), `${method} ${url}: ${await response.text()}`).toBeLessThan(300);
  return response.json();
}

async function flatVersion(request: APIRequestContext, id: string): Promise<number> {
  return (await call(request, 'get', `/flats/${id}`)).version as number;
}

test.beforeAll(async ({ playwright }) => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-roles.sql'), 'utf8'));
  cleanup();
  sql(
    `UPDATE society_member SET status = 'ACTIVE', activated_at = now() WHERE person_id IN (SELECT id FROM person WHERE mobile = '+919000000101');`,
  );
  const request = await playwright.request.newContext();
  h = { Authorization: `Bearer ${(await apiLogin(request, ADMIN)).accessToken}` };
  const wing = await call(request, 'post', '/wings', { code: 'TB', name: 'Tester B' });
  const mk = async (number: string) =>
    (
      await call(request, 'post', '/flats', {
        wingId: wing.id,
        number,
        floor: 1,
        type: 'TWO_BHK',
        use: 'RESIDENTIAL',
        area: '850',
        ownerLivesHere: true,
      })
    ).id as string;
  flat1 = await mk('1');
  flat2 = await mk('2');
  flat3 = await mk('3');
  // flat 1: owner QA 201, tenant QA 202 (with agreement)
  await call(request, 'post', `/flats/${flat1}/owners`, {
    person: { memberId: qa(1).memberId },
    ownerSince: '2020-01-01',
    flatVersion: await flatVersion(request, flat1),
  });
  await call(request, 'post', `/flats/${flat1}/tenancy`, {
    tenants: [{ memberId: qa(2).memberId }],
    primaryIndex: 0,
    movedInOn: '2026-01-01',
    flatVersion: await flatVersion(request, flat1),
  });
  tenancy1 = (await call(request, 'get', `/flats/${flat1}`)).tenantHousehold.tenancyId as string;
  // flat 2: tenant QA 203 only (nobody else)
  await call(request, 'post', `/flats/${flat2}/owners`, {
    person: { memberId: qa(5).memberId },
    ownerSince: '2020-01-01',
    flatVersion: await flatVersion(request, flat2),
  });
  await call(request, 'post', `/flats/${flat2}/tenancy`, {
    tenants: [{ memberId: qa(3).memberId }],
    primaryIndex: 0,
    movedInOn: '2026-02-01',
    flatVersion: await flatVersion(request, flat2),
  });
  // flat 3: owner QA 204 with a family member QA 206
  await call(request, 'post', `/flats/${flat3}/owners`, {
    person: { memberId: qa(4).memberId },
    ownerSince: '2020-01-01',
    flatVersion: await flatVersion(request, flat3),
  });
  await call(request, 'post', `/flats/${flat3}/family`, {
    household: 'OWNER',
    person: { memberId: qa(6).memberId },
    familyRelation: 'SON',
    movedInOn: '2022-01-01',
  });
  await request.dispose();
});
test.afterAll(cleanup);

test('BR-11 in the browser: the last move-out ends the session at once and the login is refused', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(240_000);
  // the tenant of flat 1 is logged in on a second browser
  const tenantContext = await browser.newContext();
  const tenantPage = await tenantContext.newPage();
  await startSession(tenantPage, request, qa(2));
  await tenantPage.goto('/my-flat');
  await expect(tenantPage.getByTestId('my-flat-TB-1')).toBeVisible();
  await shot(tenantPage, 'T-B-my-flat-tenant', SCREENSHOTS_F003);
  // the tenant of flat 2 holds a refresh token (a phone)
  const phone = await apiLogin(request, qa(3));

  // the admin records the move-out of flat 1 in the browser (the real screen)
  await startSession(page, request, ADMIN);
  await page.goto(`/flats/${flat1}/move-out`);
  await page.getByLabel('Move-out date').fill('2026-12-10');
  await expect(page.getByTestId('access-loss')).toContainText('QA Person 202');
  await page.getByRole('button', { name: 'Confirm' }).click();
  await expect(page.getByTestId('flat-history')).toContainText('QA Person 202');
  // and the move-out of flat 2 by the API (the second tenant)
  const t2 = (await call(request, 'get', `/flats/${flat2}`)).tenantHousehold;
  await call(request, 'post', `/flats/${flat2}/tenancy/${t2.tenancyId}/move-out`, {
    date: '2026-12-10',
    version: t2.version,
  });

  // the next click of the tenant: back on the login page
  await tenantPage.goto('/my-flat');
  await expect(tenantPage).toHaveURL(/\/login/);
  await shot(tenantPage, 'T-B-after-move-out-login', SCREENSHOTS_F003);
  expect(await fitsTheWidth(tenantPage)).toBe(true);
  // his old tokens: refused (refresh and access)
  const refreshed = await request.post(`${API}/api/v1/auth/refresh`, { data: { refreshToken: phone.refreshToken } });
  expect(refreshed.status()).toBe(401);
  const me = await request.get(`${API}/api/v1/me`, { headers: { Authorization: `Bearer ${phone.accessToken}` } });
  expect(me.status()).toBe(401);
  // a new login is refused: the answer is the neutral one, no code is useful
  forgetCodes();
  await tenantPage.goto('/login');
  await tenantPage.getByLabel('Mobile number').fill(qa(2).mobile);
  await tenantPage.getByRole('button', { name: 'Send code' }).click();
  await tenantPage.waitForTimeout(1500);
  await shot(tenantPage, 'T-B-login-after-deactivation', SCREENSHOTS_F003);
  const status = sql(`SELECT status FROM society_member WHERE id = '${qa(2).memberId}'`);
  expect(status).toBe('DEACTIVATED');
  await tenantContext.close();
});

test('the transfer screen does not name a current family member who becomes the new owner as losing access', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  await startSession(page, request, ADMIN);
  await page.goto(`/flats/${flat3}/transfer`);
  await page.getByLabel('Date of transfer').fill('2026-12-10');
  await page.getByLabel('Search a person in HSP').fill('QA Person 206');
  await page.getByRole('button', { name: /QA Person 206/ }).click();
  await expect(page.getByTestId('access-loss')).toBeVisible();
  const text = await page.getByTestId('access-loss').innerText();
  await shot(page, 'T-B-transfer-to-family-member', SCREENSHOTS_F003);
  test.info().annotations.push({ type: 'access-loss-text', description: text.replace(/\s+/g, ' ') });
  expect(text).toContain('QA Person 204');
  expect(text, 'F-003/BUG-5 fixed: the new owner is not shown as losing access').not.toContain('QA Person 206');
  expect(await fitsTheWidth(page)).toBe(true);
});

test('dates are entered with the browser language; the stored date is the one that was meant', async ({
  browser,
  request,
}) => {
  test.setTimeout(180_000);
  for (const [locale, name] of [
    ['en-US', 'T-B-date-en-US'],
    ['en-IN', 'T-B-date-en-IN'],
  ] as const) {
    const context = await browser.newContext({ locale });
    const page = await context.newPage();
    await startSession(page, request, ADMIN);
    await page.goto(`/flats/${flat3}/owners/new`);
    const field = page.getByLabel('Owner since');
    await field.fill('2026-12-10');
    // what the browser shows in the field, and the value that is sent
    const value = await field.inputValue();
    expect(value).toBe('2026-12-10');
    const shown = await page.evaluate(() =>
      new Intl.DateTimeFormat(undefined, { dateStyle: 'short' }).format(new Date(2026, 11, 10)),
    );
    test.info().annotations.push({ type: `intl-short-${locale}`, description: shown });
    await shot(page, name, SCREENSHOTS_F003);
    await context.close();
  }
  // the other end of the API: the date typed as 12/10/2026 or 10-12-2026 is refused, never read as another day
  for (const text of ['12/10/2026', '10-12-2026', '2026-12-1']) {
    const response = await request.post(`${API}/api/v1/flats/${flat3}/owners`, {
      headers: h,
      data: { person: { memberId: qa(1).memberId }, ownerSince: text, flatVersion: 0 },
    });
    expect(response.status()).toBe(400);
  }
  // the move-out of the test above stored the day that was typed
  expect(sql(`SELECT moved_out_on::text FROM tenancy WHERE id = '${tenancy1}'`)).toBe('2026-12-10');
});

test('every new screen fits a phone, with screenshots, as admin and as resident', async ({ page, request }) => {
  test.setTimeout(240_000);
  await startSession(page, request, ADMIN);
  const pages: [string, string][] = [
    [`/flats/${flat3}`, 'flat3'],
    [`/flats/${flat3}/owners/new`, 'owners-new'],
    [`/flats/${flat1}/tenancy/new`, 'tenancy-new'],
    [`/flats/${flat3}/family/new`, 'family-new'],
    [`/flats/${flat3}/transfer`, 'transfer'],
    [`/flats/${flat1}`, 'flat1-history'],
    ['/flats', 'flats'],
    ['/people', 'people'],
  ];
  for (const [url, name] of pages) {
    await page.goto(url);
    await page.waitForLoadState('networkidle');
    await shot(page, `T-B-${name}`, SCREENSHOTS_F003);
    await page.setViewportSize({ width: 390, height: 844 });
    expect(await fitsTheWidth(page), `${url} at 390 px`).toBe(true);
    await page.setViewportSize({ width: 1280, height: 800 });
  }
  // the household actions of the flat (menu per person), at 390 px
  await page.goto(`/flats/${flat3}`);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.waitForLoadState('networkidle');
  await page.getByText('End', { exact: true }).nth(1).click({ timeout: 15_000 });
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(SCREENSHOTS_F003, 'T-B-flat3-end-dialog-390.png'), fullPage: false });
  expect(await fitsTheWidth(page)).toBe(true);
  await page.getByRole('button', { name: 'Cancel' }).click();
  await page.getByText('Correct dates', { exact: true }).first().click();
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(SCREENSHOTS_F003, 'T-B-flat3-dates-dialog-390.png'), fullPage: false });
  expect(await fitsTheWidth(page)).toBe(true);
  await page.getByRole('button', { name: 'Cancel' }).click();
  await page.setViewportSize({ width: 1280, height: 800 });

  // the resident (owner QA 204 of flat 3): own flat, no admin screens
  const owner = await page.context().browser()!.newContext();
  const ownerPage = await owner.newPage();
  await startSession(ownerPage, request, qa(4));
  await ownerPage.goto('/my-flat');
  await expect(ownerPage.getByTestId('my-flat-TB-3')).toBeVisible();
  await expect(ownerPage.getByText('TB-1')).toHaveCount(0);
  await expect(ownerPage.getByText('TB-2')).toHaveCount(0);
  await shot(ownerPage, 'T-B-my-flat-owner', SCREENSHOTS_F003);
  await ownerPage.setViewportSize({ width: 390, height: 844 });
  expect(await fitsTheWidth(ownerPage)).toBe(true);
  // the admin screens of another flat and of residents are refused
  for (const url of [`/flats/${flat1}`, `/flats/${flat3}/transfer`, '/flats/link-residents', '/people']) {
    await ownerPage.goto(url);
    await ownerPage.waitForLoadState('networkidle');
    await expect(ownerPage.getByText('You do not have access').first(), url).toBeVisible();
  }
  await shot(ownerPage, 'T-B-resident-denied', SCREENSHOTS_F003);
  await owner.close();
});

test('US-10: unusual old labels, a hand choice, and the filter "Not linked"', async ({ page, request }) => {
  test.setTimeout(240_000);
  sql(`UPDATE society_member SET flat_label = 'tb 1', roles = ARRAY['OWNER']::varchar[] WHERE id = '${qa(5).memberId}';
       UPDATE society_member SET flat_label = 'TB/2' WHERE id = '${qa(1).memberId}';
       UPDATE society_member SET flat_label = 'Tower 9, Wing Q' WHERE id = '${qa(2).memberId}';
       UPDATE society_member SET flat_label = NULL WHERE id = '${qa(3).memberId}';
       UPDATE society_member SET status = 'ACTIVE', roles = ARRAY['TENANT']::varchar[], roles_follow_links = false WHERE id = '${qa(2).memberId}';
       UPDATE society_member SET roles_follow_links = false WHERE id IN ('${qa(1).memberId}','${qa(5).memberId}','${qa(3).memberId}');
       UPDATE society_member SET status = 'ACTIVE', roles = ARRAY['FAMILY_MEMBER']::varchar[] WHERE id = '${qa(3).memberId}';`);
  await startSession(page, request, ADMIN);
  await page.goto('/flats/link-residents');
  await page.waitForLoadState('networkidle');
  await shot(page, 'T-B-link-residents-odd-labels', SCREENSHOTS_F003);
  await expect(page.getByTestId(`proposal-${qa(5).memberId}`)).toContainText('TB-1');
  await expect(page.getByTestId(`proposal-${qa(1).memberId}`)).toContainText('TB-2');
  await expect(page.getByTestId(`proposal-${qa(2).memberId}`)).toContainText('Tower 9, Wing Q');
  await expect(page.getByTestId(`proposal-${qa(3).memberId}`)).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  expect(await fitsTheWidth(page)).toBe(true);
  await page.setViewportSize({ width: 1280, height: 800 });
  // the people list: the filter "Not linked"
  await page.goto('/people');
  await page.getByLabel('Flat link').selectOption('false');
  await page.waitForLoadState('networkidle');
  await expect(page.getByText('QA Person 205')).toBeVisible();
  await expect(page.getByText('Asha Patil')).toHaveCount(0);
  await shot(page, 'T-B-people-not-linked', SCREENSHOTS_F003);
  // nobody was linked and nobody lost a role
  expect(
    sql(`SELECT count(*) FROM society_member WHERE roles_follow_links = false AND flat_label IS NOT NULL`),
  ).not.toBe('0');
  expect(sql(`SELECT count(*) FROM society_member WHERE status = 'DEACTIVATED'`)).toBe('0');
});

test('PersonPicker with a deactivated person: "give access back" is asked, and access comes back only with it', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  // QA Person 201 (owner of flat 1 in the set-up) was deactivated by the admin
  sql(`UPDATE society_member SET status = 'DEACTIVATED' WHERE id = '${qa(1).memberId}'`);
  await startSession(page, request, ADMIN);
  await page.goto(`/flats/${flat3}/owners/new`);
  await page.getByLabel('Search a person in HSP').fill('QA Person 201');
  await page.getByRole('button', { name: /QA Person 201/ }).click();
  await page.getByLabel('Owner since').fill('2026-12-01');
  await expect(page.getByText('This person was deactivated. Give access back.')).toBeVisible();
  await shot(page, 'T-B-picker-deactivated', SCREENSHOTS_F003);
  // without the box the server asks again: the screen shows an error, nothing is saved
  await page.getByRole('button', { name: 'Save' }).click();
  await page.waitForTimeout(1000);
  await shot(page, 'T-B-picker-deactivated-refused', SCREENSHOTS_F003);
  expect(sql(`SELECT status FROM society_member WHERE id = '${qa(1).memberId}'`)).toBe('DEACTIVATED');
  await expect(page).toHaveURL(/owners\/new/);
  // with the box: linked, active again
  await page.getByLabel('This person was deactivated. Give access back.').check();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page).toHaveURL(new RegExp(`/flats/${flat3}$`), { timeout: 15_000 });
  expect(sql(`SELECT status FROM society_member WHERE id = '${qa(1).memberId}'`)).toBe('ACTIVE');
});

test('AC-7.8: a family member added by a resident shows "added by <name>" to the admin on the flat', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  const owner = await apiLogin(request, qa(4));
  const added = await request.post(`${API}/api/v1/my-flats/${flat3}/family`, {
    headers: { Authorization: `Bearer ${owner.accessToken}` },
    data: {
      name: 'Added By Owner',
      mobile: '9000000601',
      email: 'u9000000601@example.in',
      familyRelation: 'DAUGHTER',
    },
  });
  expect(added.status(), await added.text()).toBe(201);
  await startSession(page, request, ADMIN);
  await page.goto(`/flats/${flat3}`);
  await expect(page.getByTestId('owner-household')).toContainText('Added By Owner');
  await expect(page.getByTestId('owner-household')).toContainText(/added by QA Person 204/i, { timeout: 3000 });
  await shot(page, 'T-B-flat3-added-by', SCREENSHOTS_F003);
});

test('AC-9.1: My flat shows the status (Invited or Active) of the people of the household', async ({
  browser,
  request,
}) => {
  test.setTimeout(120_000);
  const context = await browser.newContext();
  const page = await context.newPage();
  await startSession(page, request, qa(4));
  await page.goto('/my-flat');
  await expect(page.getByTestId('my-flat-TB-3')).toBeVisible();
  await expect(page.getByTestId('my-flat-TB-3')).toContainText(/Invited|Active/, { timeout: 3000 });
  await shot(page, 'T-B-my-flat-status', SCREENSHOTS_F003);
  await context.close();
});

/**
 * F-003/BUG-6 re-check (round 2): every date field of slice B writes the chosen day as "10-Dec-2026" under the field, in a browser
 * with the month-first language (en-US), at 1280 and 390 px, and the hint follows a changed value and a cleared field.
 */
test('BUG-6: every date field of slice B shows the chosen day as 10-Dec-2026 (en-US, 1280 and 390 px)', async ({
  browser,
  request,
}) => {
  test.setTimeout(240_000);
  const context = await browser.newContext({ locale: 'en-US' });
  const page = await context.newPage();
  await startSession(page, request, ADMIN);
  // a tenancy with an agreement on flat 3, to reach the agreement dialog
  await call(request, 'post', `/flats/${flat3}/tenancy`, {
    tenants: [{ memberId: qa(5).memberId }],
    primaryIndex: 0,
    movedInOn: '2026-03-01',
    flatVersion: await flatVersion(request, flat3),
  });

  const checkAll = async (what: string, expectedCount: number) => {
    for (const size of [
      { width: 1280, height: 800 },
      { width: 390, height: 844 },
    ]) {
      await page.setViewportSize(size);
      const inputs = page.locator('input[type="date"]');
      await expect(inputs, `${what}: number of date fields`).toHaveCount(expectedCount);
      for (let i = 0; i < expectedCount; i += 1) {
        const input = inputs.nth(i);
        await input.fill('2026-12-10');
        const id = await input.getAttribute('id');
        await expect(page.locator(`#${id}-hint`), `${what} #${id} ${size.width}px`).toHaveText('10-Dec-2026');
        await input.fill('2026-01-05');
        await expect(page.locator(`#${id}-hint`), `${what} #${id} changed`).toHaveText('05-Jan-2026');
        await input.fill('');
        await expect(page.locator(`#${id}-hint`), `${what} #${id} cleared`).toHaveCount(0);
        await input.fill('2026-12-10');
      }
      expect(await fitsTheWidth(page), `${what} fits ${size.width}px`).toBe(true);
    }
  };
  const screens: [string, number, string][] = [
    [`/flats/${flat3}/owners/new`, 1, 'owners-new'],
    [`/flats/${flat3}/transfer`, 1, 'transfer'],
    [`/flats/${flat3}/family/new`, 1, 'family-new'],
    [`/flats/${flat1}/tenancy/new`, 4, 'tenancy-new'],
  ];
  for (const [url, count, name] of screens) {
    await page.goto(url);
    await page.waitForLoadState('networkidle');
    await checkAll(url, count);
    await shot(page, `T-B-date-hint-${name}`, SCREENSHOTS_F003);
  }
  // dialogs on the flat page: End, Correct dates (existing dates shown), the agreement
  await page.goto(`/flats/${flat3}`);
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.getByText('End', { exact: true }).first().click();
  await checkAll('End dialog', 1);
  await shot(page, 'T-B-date-hint-end-dialog', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Cancel' }).click();
  await page.getByText('Correct dates', { exact: true }).first().click();
  const existing = page.locator('input[type="date"]').first();
  const existingValue = await existing.inputValue();
  expect(existingValue).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  // the hint of a date the form filled in shows that day, not an empty text
  await expect(page.locator('#moved-in-date-hint')).toHaveText(/^\d{2}-[A-Z][a-z]{2}-\d{4}$/);
  await shot(page, 'T-B-date-hint-correct-dates', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Cancel' }).click();
  // the agreement dialog of the tenancy
  await page
    .getByRole('button', { name: /agreement/i })
    .first()
    .click();
  await checkAll('Agreement dialog', 3);
  await shot(page, 'T-B-date-hint-agreement', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Cancel' }).click();
  // the resident's My flat: add a family member, and remove one
  const ownerContext = await browser.newContext({ locale: 'en-US' });
  const ownerPage = await ownerContext.newPage();
  await startSession(ownerPage, request, qa(4));
  await ownerPage.goto('/my-flat');
  await ownerPage.getByRole('button', { name: 'Add family member' }).click();
  for (const size of [
    { width: 1280, height: 800 },
    { width: 390, height: 844 },
  ]) {
    await ownerPage.setViewportSize(size);
    const input = ownerPage.locator('input[type="date"]').first();
    await input.fill('2026-12-10');
    await expect(ownerPage.locator(`#${await input.getAttribute('id')}-hint`)).toHaveText('10-Dec-2026');
    expect(await fitsTheWidth(ownerPage)).toBe(true);
    await shot(ownerPage, 'T-B-date-hint-my-flat-add', SCREENSHOTS_F003);
  }
  await ownerPage.getByRole('button', { name: 'Cancel' }).click();
  await ownerPage.getByRole('button', { name: 'Remove' }).first().click();
  const removeDate = ownerPage.locator('input[type="date"]').first();
  await removeDate.fill('2026-12-10');
  await expect(ownerPage.locator(`#${await removeDate.getAttribute('id')}-hint`)).toHaveText('10-Dec-2026');
  await shot(ownerPage, 'T-B-date-hint-my-flat-remove', SCREENSHOTS_F003);
  await ownerContext.close();
  await context.close();
});
