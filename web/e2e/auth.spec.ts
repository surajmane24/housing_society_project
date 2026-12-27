import { mkdirSync } from 'node:fs';
import { sql } from './db';
import path from 'node:path';
import { WEB, expect, test, ADMIN, API, RESIDENT, SCREENSHOTS, knownMailIds, logInWithCode, shot } from './support';

const STATE_DIR = path.resolve(import.meta.dirname, '../.e2e-state');
mkdirSync(STATE_DIR, { recursive: true });
const STATE = path.join(STATE_DIR, 'admin-state.json');
const ENDED_STATE = path.join(STATE_DIR, 'admin-ended-state.json');

/** Counts audit rows of an action in the test database (used to show that no session was ended by token reuse). */
function auditCount(action: string): number {
  return Number(sql(`select count(*) from audit_log where action='${action}'`));
}

test.describe.configure({ mode: 'serial' });
let firstCodeAt = 0;

test('S-1 to S-4: log in, welcome step, home, profile, status, nothing readable in storage', async ({
  page,
  context,
  request,
}) => {
  // AC-2.7: a page that needs a login leads to the login, and remembers where we wanted to go (AC-2.3)
  await page.goto('/profile');
  await expect(page).toHaveURL(/\/login\?next=%2Fprofile$/);
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();
  await shot(page, 'S-1-login');

  // AC-1.3: a wrong number shows an error on the field and sends no code
  const knownBefore = await knownMailIds(request, ADMIN.digits);
  await page.getByLabel('Mobile number').fill('12345');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.locator('#mobile-error')).toContainText('Enter a valid Indian mobile number');
  await shot(page, 'S-1-login-error');
  expect((await knownMailIds(request, ADMIN.digits)).size).toBe(knownBefore.size);

  // AC-1.1: the number in another notation, the code screen with the masked number; AC-1.7: send again waits
  await page.getByLabel('Mobile number').fill(ADMIN.mobile);
  await page.getByRole('button', { name: 'Send code' }).click();
  firstCodeAt = Date.now();
  await expect(page.getByTestId('code-sent-to')).toHaveText(
    'If this number is registered, we sent a code to the e-mail address registered for it',
  );
  await expect(page.getByTestId('code-number')).toHaveText('Mobile number: +91 ******0101');
  await expect(page.getByTestId('code-valid-for')).toHaveText('Valid for 10 minutes');
  await expect(page.locator('body')).not.toContainText('@'); // no part of any address (F-025 AC-4.2)
  await expect(page.getByRole('button', { name: /Send again in 0:\d\d/ })).toBeDisabled();
  await shot(page, 'S-2-code');

  // AC-1.5: a wrong code says so and how many tries are left
  await page.getByLabel('Code', { exact: true }).fill('000000');
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByRole('alert').filter({ hasText: 'Wrong code' })).toContainText('Wrong code. Tries left: 4.');
  await shot(page, 'S-2-code-wrong');

  // AC-1.2: the right code (read from Mailpit, AC-8.5)
  const { newLoginCode } = await import('./support');
  const code = await newLoginCode(request, ADMIN.digits, knownBefore);
  await page.getByLabel('Code', { exact: true }).fill(code);
  await page.getByRole('button', { name: 'Log in' }).click();

  // AC-5.6: the first login of an invited person shows the welcome step first
  await expect(page).toHaveURL(/\/welcome$/);
  await expect(page.getByLabel('Your name')).toHaveValue(ADMIN.name);
  await expect(page.getByTestId('privacy-note')).toBeVisible();
  await shot(page, 'S-3-welcome');
  await page.getByRole('button', { name: 'Continue' }).click();

  // AC-1.2, AC-4.5: home with name, society, roles and the menu with "People"
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByTestId('greeting')).toHaveText(`Hello, ${ADMIN.name}`);
  await expect(page.getByTestId('home-society')).toHaveText(ADMIN.society);
  await expect(page.getByTestId('home-roles')).toHaveText('Society Admin');
  await expect(page.getByRole('navigation').getByRole('link', { name: 'People' })).toBeVisible();
  await shot(page, 'S-4-home');

  // S-8 and S-9 (the status screen of F-001 stays reachable, DC-1 / DC-2 start from here)
  await page.getByRole('navigation').getByRole('link', { name: 'My profile' }).click();
  await expect(page.getByTestId('profile-name')).toHaveText(ADMIN.name);
  await expect(page.getByTestId('profile-mobile')).toHaveText('+919000000101');
  await shot(page, 'S-8-profile');
  await page.getByRole('link', { name: 'System status' }).click();
  await expect(page.getByTestId('api-status')).toHaveText('Connected');
  await shot(page, 'S-9-status');

  // AC-2.8: the renewal token is a cookie that scripts cannot read, and nothing is in the page storage
  const cookies = await context.cookies();
  // F-025 AC-12.3: the same for the mark of this device
  for (const name of ['hsp_refresh', 'hsp_device']) {
    const cookie = cookies.find((c) => c.name === name);
    expect(cookie, name).toMatchObject({ httpOnly: true, sameSite: 'Strict', path: '/api/v1/auth' });
  }
  const visible = await page.evaluate(() => ({
    cookie: document.cookie,
    local: JSON.stringify({ ...window.localStorage }),
    session: JSON.stringify({ ...window.sessionStorage }),
  }));
  expect(visible.cookie).toBe('');
  expect(visible.session).toBe('{}');
  expect(visible.local).not.toMatch(/eyJ|token/i);
  await context.storageState({ path: STATE });
});

test('AC-2.1: closing the browser and opening it again keeps the person logged in', async ({ browser }) => {
  const context = await browser.newContext({ storageState: STATE });
  const page = await context.newPage();
  await page.goto('/profile');
  await expect(page.getByTestId('profile-name')).toHaveText(ADMIN.name);
  await context.storageState({ path: STATE });
  await context.close();
});

for (const webLocks of [true, false]) {
  test(`AC-2.2: two tabs renew at the same moment and both stay logged in (${webLocks ? 'with' : 'without'} Web Locks)`, async ({
    browser,
  }) => {
    const reuseBefore = auditCount('SESSION_REUSED');
    const context = await browser.newContext({ storageState: STATE });
    if (!webLocks)
      await context.addInitScript(() => Object.defineProperty(Navigator.prototype, 'locks', { value: undefined }));
    const [one, two] = [await context.newPage(), await context.newPage()];
    // Both tabs get a 401 for their first /me call, so both have to renew once more on top of the renewal at page load
    let refreshCalls = 0;
    for (const page of [one, two]) {
      let refused = false;
      await page.route('**/api/v1/me', async (route) => {
        if (!refused && route.request().method() === 'GET') {
          refused = true;
          await route.fulfill({
            status: 401,
            contentType: 'application/problem+json',
            body: '{"status":401,"code":"UNAUTHORIZED","title":"x"}',
          });
        } else await route.continue();
      });
      page.on('request', (r) => {
        if (r.url().endsWith('/api/v1/auth/refresh')) refreshCalls++;
      });
    }
    await Promise.all([one.goto('/profile'), two.goto('/profile')]);
    await expect(one.getByTestId('profile-name')).toHaveText(ADMIN.name);
    await expect(two.getByTestId('profile-name')).toHaveText(ADMIN.name);
    expect(await one.evaluate(() => typeof navigator.locks)).toBe(webLocks ? 'object' : 'undefined');
    expect(refreshCalls).toBeGreaterThanOrEqual(4);
    // still logged in after a reload of either tab, and no session was ended as "token reused"
    await one.reload();
    await expect(one.getByTestId('profile-name')).toHaveText(ADMIN.name);
    await two.reload();
    await expect(two.getByTestId('profile-name')).toHaveText(ADMIN.name);
    expect(auditCount('SESSION_REUSED')).toBe(reuseBefore);
    await context.storageState({ path: STATE });
    await context.close();
  });
}

test('AC-2.4: log out, the Back button shows nothing personal, the other tab leaves too, the old session is refused', async ({
  browser,
  request,
}) => {
  const context = await browser.newContext({ storageState: STATE });
  await context.storageState({ path: ENDED_STATE }); // the session that is about to end, kept for the next test
  const one = await context.newPage();
  const two = await context.newPage();
  await one.goto('/');
  await one.getByRole('navigation').getByRole('link', { name: 'My profile' }).click();
  await two.goto('/profile');
  await expect(one.getByTestId('profile-name')).toHaveText(ADMIN.name);
  await expect(two.getByTestId('profile-name')).toHaveText(ADMIN.name);

  await one.getByRole('button', { name: 'Log out', exact: true }).click();
  await expect(one).toHaveURL(/\/login$/);
  await expect(one.getByRole('heading', { name: 'Log in' })).toBeVisible();
  await shot(one, 'S-1-after-logout');
  // the second tab follows (BroadcastChannel)
  await expect(two).toHaveURL(/\/login$/);

  // Back button: the home page of before is not shown from memory; the login page comes instead, with no personal data
  await one.goBack();
  await expect(one.getByRole('heading', { name: 'Log in' })).toBeVisible({ timeout: 15_000 });
  await expect(one).toHaveURL(/\/login/);
  await shot(one, 'S-1-after-back');
  await expect(one.locator('body')).not.toContainText(ADMIN.name);
  // the cookie of the ended session is refused by the API
  const refused = await request.post(`${API}/api/v1/auth/refresh`, {
    headers: { Origin: WEB, Cookie: await readRefreshCookie() },
  });
  expect(refused.status()).toBe(401);
  await context.close();
});

async function readRefreshCookie(): Promise<string> {
  const { readFile } = await import('node:fs/promises');
  const state = JSON.parse(await readFile(ENDED_STATE, 'utf8')) as {
    cookies: { name: string; value: string; httpOnly: boolean }[];
  };
  const c = state.cookies.find((x) => x.name === 'hsp_refresh');
  return c ? `${c.name}=${c.value}` : '';
}

test('AC-2.3, 2.5: an ended session shows "Please log in again", the wanted page opens after login; log out of all devices', async ({
  browser,
  request,
}) => {
  // wait until the 60 seconds between two codes for this number are over (BR-6)
  const wait = 62_000 - (Date.now() - firstCodeAt);
  if (wait > 0) await new Promise((r) => setTimeout(r, wait));
  const context = await browser.newContext({ storageState: ENDED_STATE });
  const page = await context.newPage();
  await page.goto('/profile');
  await expect(page).toHaveURL(/\/login\?next=%2Fprofile$/);
  await expect(page.getByText('Please log in again.')).toBeVisible();
  await shot(page, 'S-1-session-ended');
  await logInWithCode(page, request, ADMIN);
  await expect(page).toHaveURL(/\/profile$/);
  await expect(page.getByTestId('profile-name')).toHaveText(ADMIN.name);

  // AC-2.5: log out of all devices (with a question first); every session of the person ends
  await page.getByRole('button', { name: 'Log out of all devices' }).click();
  await expect(page.getByRole('alertdialog')).toContainText('Every session of yours ends');
  await shot(page, 'S-8-logout-all-confirm');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Log out of all devices' }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.goto('/profile');
  await expect(page).toHaveURL(/\/login\?next=%2Fprofile$/);
  await context.close();
});

test('AC-3.2: a resident sees no People in the menu and "You do not have access" on its address', async ({
  page,
  request,
}) => {
  await page.goto('/login');
  await logInWithCode(page, request, RESIDENT);
  await expect(page.getByTestId('greeting')).toHaveText(`Hello, ${RESIDENT.name}`);
  await expect(page.getByTestId('home-roles')).toHaveText('Owner');
  await expect(page.getByRole('navigation').getByRole('link', { name: 'People' })).toHaveCount(0);
  await shot(page, 'S-4-home-resident');
  await page.goto('/people');
  await expect(page.getByTestId('forbidden')).toContainText('You do not have access');
  await shot(page, 'S-4-no-access');
  await page.goto('/status');
  await expect(page.getByTestId('api-status')).toHaveText('Connected');
});

test('AC-8.1: security headers on the login page and on the home page', async ({ request }) => {
  for (const p of ['/login', '/', '/profile']) {
    const response = await request.get(p, { maxRedirects: 0 });
    const h = response.headers();
    expect(h['content-security-policy'], p).toContain("frame-ancestors 'none'");
    expect(h['content-security-policy'], p).toMatch(/script-src 'self' 'nonce-[A-Za-z0-9+/=]+' 'strict-dynamic'/);
    expect(h['x-content-type-options'], p).toBe('nosniff');
    expect(h['referrer-policy'], p).toBe('strict-origin-when-cross-origin');
    expect(h['x-powered-by'], p).toBeUndefined();
    expect(h['cache-control'], p).toContain('no-store');
  }
});

test.afterAll(() => {
  void SCREENSHOTS;
});
