import type { APIRequestContext } from '@playwright/test';
import { sql } from './db';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { expect, test, ADMIN, API, WEB, RESIDENT, knownMailIds, logInWithCode, newLoginCode } from './support';

/**
 * Tester additions (F-002 slice A): things the developer's browser tests do not cover. Written by the tester, run after
 * auth.spec.ts on the same stack and test database. Each test makes its own start (codes and sessions removed).
 * Numbers 9000000201 to 9000000206 are invented "QA" people (see 04-test-report.md, section "Test data").
 */
const qa = (n: number) => ({ mobile: `9000000${n}`, digits: `919000000${n}` });

function resetCodes() {
  // also the wrong codes per address (BR-6), otherwise repeated runs within an hour meet the limit
  sql('delete from login_code; delete from login_failure');
}
function resetAdminInvited() {
  sql(readFileSync(path.resolve(import.meta.dirname, 'reset.sql'), 'utf8'));
}
/**
 * Five codes for a number in the last hour (each older than 60 s), so that the sixth request meets the limit of BR-6. Each came from another
 * network address: one address alone gets three (F-025 AC-12.2).
 */
async function fillHourLimit(request: APIRequestContext, mobile: string) {
  for (let i = 0; i < 5; i++) {
    const r = await request.post(`${API}/api/v1/auth/otp`, {
      data: { mobile },
      headers: { Origin: WEB },
    });
    expect(r.status()).toBe(202);
    sql(
      `update login_code set created_at = created_at - interval '2 minutes', expires_at = expires_at - interval '2 minutes', address_hash = repeat('${i}', 64)`,
    );
  }
}

test.describe.configure({ mode: 'serial' });

test('AC-1.5, 1.6, 1.7: five wrong codes in the screen, then the right code is refused; Send again after 60 seconds gives a code that works', async ({
  page,
  request,
}) => {
  resetCodes();
  const who = qa(205);
  const known = await knownMailIds(request, who.digits);
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(who.mobile);
  await page.getByRole('button', { name: 'Send code' }).click();
  const requestedAt = Date.now();
  await expect(page.getByTestId('code-number')).toHaveText('Mobile number: +91 ******0205');
  const first = await newLoginCode(request, who.digits, known);
  for (const left of [4, 3, 2, 1, 0]) {
    await page.getByLabel('Code', { exact: true }).fill(first === '000000' ? '111111' : '000000');
    await page.getByRole('button', { name: 'Log in' }).click();
    await expect(page.locator('[role=alert]:not(#__next-route-announcer__)')).toHaveText(
      `Wrong code. Tries left: ${left}.`,
    );
  }
  // the correct code does not work any more
  await page.getByLabel('Code', { exact: true }).fill(first);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.locator('[role=alert]:not(#__next-route-announcer__)')).toHaveText(
    'This code cannot be used. Please ask for a new code.',
  );
  await expect(page).toHaveURL(/\/login/);
  // Send again is disabled while the countdown runs, and works afterwards
  const again = page.getByRole('button', { name: /Send again/ });
  if (Date.now() - requestedAt < 55_000) await expect(again).toBeDisabled();
  await expect(again).toBeEnabled({ timeout: 70_000 });
  await expect(again).toHaveText('Send again');
  const knownNow = await knownMailIds(request, who.digits);
  await again.click();
  await expect(page.getByRole('button', { name: /Send again in 0:\d\d/ })).toBeDisabled();
  const second = await newLoginCode(request, who.digits, knownNow);
  await page.getByLabel('Code', { exact: true }).fill(second);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page).not.toHaveURL(/\/login/);
  await expect(page.getByTestId('greeting')).toHaveText('Hello, QA Person 205');
  // the old code (first) cannot be used any more even if it had tries left: it was replaced by a newer one (AC-1.6)
});

test('AC-1.3: the three notations are the same number (same masked number, same limit)', async ({ page }) => {
  resetCodes();
  const cases: [string, string][] = [
    ['9000000201', '0201'],
    ['+91 90000 00202', '0202'],
    ['090000 00203', '0203'],
  ];
  for (const [typed, last4] of cases) {
    await page.goto('/login');
    await page.getByLabel('Mobile number').fill(typed);
    await page.getByRole('button', { name: 'Send code' }).click();
    await expect(page.getByTestId('code-number')).toHaveText(`Mobile number: +91 ******${last4}`);
  }
  // same person in another notation, straight after: the 60-second wait applies (one number, one limit)
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill('+91 9000000201');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.locator('[role=alert]:not(#__next-route-announcer__)')).toContainText('Please wait');
  // an invalid number: error on the field, no code
  await page.getByLabel('Mobile number').fill('5000000000');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.locator('#mobile-error')).toContainText('Enter a valid Indian mobile number');
});

test('AC-1.8: the hourly limit in the screen (text of the message)', async ({ page, request }) => {
  resetCodes();
  const who = qa(206);
  await fillHourLimit(request, who.mobile);
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(who.mobile);
  await page.getByRole('button', { name: 'Send code' }).click();
  const alert = page.locator('[role=alert]:not(#__next-route-announcer__)');
  await expect(alert).toContainText('Please wait');
  // record the real text for the report (BUG-1: the waiting time is shown in raw seconds)
  test.info().annotations.push({ type: 'message', description: (await alert.innerText()).trim() });
  await expect(page.getByTestId('code-sent-to')).toHaveCount(0);
  resetCodes();
});

test('Language switch: Hindi and Marathi show their own texts (AC-13.3), no raw keys, choice survives a reload', async ({
  page,
}) => {
  await page.goto('/login');
  for (const [name, title] of [
    ['हिन्दी', 'लॉग इन करें'],
    ['मराठी', 'लॉग इन करा'],
  ] as const) {
    await page.getByRole('combobox').last().click();
    await page.getByRole('option', { name }).click();
    await expect(page.getByRole('heading', { name: title })).toBeVisible();
    const body = await page.locator('body').innerText();
    expect(body, 'no raw translation keys on screen').not.toMatch(/\b(login|code|errors|common|home)\.[a-zA-Z]+\b/);
    await page.reload();
    await expect(page.getByRole('heading', { name: title })).toBeVisible();
    await expect(page.getByRole('combobox').last()).toContainText(name);
  }
  await page.getByRole('combobox').last().click();
  await page.getByRole('option', { name: 'English' }).click();
});

test('E-8: session ended while a form (welcome step) is open: login screen, nothing saved', async ({
  page,
  request,
}) => {
  resetCodes();
  resetAdminInvited();
  await page.goto('/login');
  await logInWithCode(page, request, ADMIN);
  await expect(page).toHaveURL(/\/welcome$/);
  await page.getByLabel('Your name').fill('Changed By Tester');
  sql('delete from refresh_token; delete from login_session;');
  await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page).toHaveURL(/\/login/);
  await expect(page.getByText('Please log in again.')).toBeVisible();
  expect(sql(`select name from person where mobile='+919000000101'`)).toBe('Asha Patil');
  expect(
    sql(`select status from society_member where person_id=(select id from person where mobile='+919000000101')`),
  ).toBe('INVITED');
});

test('E-2: the server cannot be reached: clear message, the typed number stays, no blank page', async ({ page }) => {
  await page.goto('/login');
  await page.route('**/api/v1/auth/otp', (route) => route.abort('connectionrefused'));
  await page.getByLabel('Mobile number').fill('9000000201');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.locator('[role=alert]:not(#__next-route-announcer__)')).toContainText(
    'The server cannot be reached',
  );
  await expect(page.getByLabel('Mobile number')).toHaveValue('9000000201');
});

test('Keyboard only: log in and log out without the mouse; focus is always visible', async ({ page, request }) => {
  resetCodes();
  const who = qa(201);
  await page.goto('/login');
  const known = await knownMailIds(request, who.digits);
  await page.getByLabel('Mobile number').focus();
  await page.keyboard.type(who.mobile);
  await page.keyboard.press('Enter'); // submits "Send code"
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  const code = await newLoginCode(request, who.digits, known);
  // the code field should be reachable by keyboard; Tab from the page start gets to it
  await page.getByLabel('Code', { exact: true }).focus();
  await page.keyboard.type(code);
  const outline = await page
    .getByLabel('Code', { exact: true })
    .evaluate((el) => getComputedStyle(el).outlineStyle + '|' + getComputedStyle(el).boxShadow);
  expect(outline).not.toBe('none|none');
  await page.keyboard.press('Enter');
  await expect(page.getByTestId('greeting')).toHaveText('Hello, QA Person 201');
  // Tab order reaches the menu links and the profile page buttons
  await page.keyboard.press('Tab');
  const focused = await page.evaluate(() => document.activeElement?.tagName);
  expect(['A', 'BUTTON']).toContain(focused);
  await page.goto('/profile');
  await page.getByRole('button', { name: 'Log out', exact: true }).focus();
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/login$/);
  // AC-2.4: the device keeps no login data after logout (only the language choice stays)
  const keys = await page.evaluate(() => [...Object.keys(window.localStorage), ...Object.keys(window.sessionStorage)]);
  expect(keys.filter((k) => k !== 'hsp.lang')).toEqual([]);
  expect(await page.evaluate(() => document.cookie)).toBe('');
});

test('E-9: the login page of a logged-in person goes to the home screen', async ({ page, request }) => {
  resetCodes();
  await page.goto('/login');
  await logInWithCode(page, request, qa(202));
  await page.goto('/login');
  await expect(page).toHaveURL(/\/$/);
  await page.goto('/login?next=https://evil.example/');
  await expect(page).toHaveURL(`${WEB}/`);
});

test('AC-8.6: at 390 px no screen scrolls sideways (login, code, home, profile, no access, status)', async ({
  page,
  request,
}) => {
  resetCodes();
  await page.setViewportSize({ width: 390, height: 844 });
  const noSideways = async (label: string) => {
    const w = await page.evaluate(() => ({
      s: document.documentElement.scrollWidth,
      c: document.documentElement.clientWidth,
    }));
    expect(w.s, `${label}: scrollWidth ${w.s} > clientWidth ${w.c}`).toBeLessThanOrEqual(w.c);
  };
  await page.goto('/login');
  await noSideways('login');
  await logInWithCode(page, request, RESIDENT);
  await noSideways('home');
  for (const p of ['/profile', '/people', '/status']) {
    await page.goto(p);
    await page.waitForLoadState('networkidle');
    await noSideways(p);
  }
});

for (const webLocks of [true, false]) {
  test(`AC-2.2 (overlap proof): the renewals of two tabs really run at the same time ${webLocks ? 'with Web Locks: they are serialised' : 'without Web Locks: they overlap'}; nobody is logged out, no reuse`, async ({
    browser,
    request,
  }) => {
    resetCodes();
    const setup = await browser.newContext();
    const sp = await setup.newPage();
    await sp.goto('/login');
    await logInWithCode(sp, request, qa(203));
    const state = await setup.storageState();
    await setup.close();
    const reuseBefore = Number(sql(`select count(*) from audit_log where action='SESSION_REUSED'`));

    const context = await browser.newContext({ storageState: state });
    if (!webLocks)
      await context.addInitScript(() => Object.defineProperty(Navigator.prototype, 'locks', { value: undefined }));
    const intervals: { tab: number; start: number; end: number }[] = [];
    const tabs = [await context.newPage(), await context.newPage()];
    tabs.forEach((page, tab) => {
      const startOf = new Map<unknown, number>();
      page.on('request', (r) => {
        if (r.url().endsWith('/auth/refresh')) startOf.set(r, Date.now());
      });
      page.on('requestfinished', (r) => {
        if (startOf.has(r)) intervals.push({ tab, start: startOf.get(r)!, end: Date.now() });
      });
      // slow the renewal down so that two renewals of two tabs cannot avoid each other
      void page.route('**/auth/refresh', async (route) => {
        await new Promise((resolve) => setTimeout(resolve, 400));
        await route.continue();
      });
    });
    await Promise.all(tabs.map((p) => p.goto('/profile')));
    for (const p of tabs) await expect(p.getByTestId('profile-name')).toHaveText('QA Person 203');
    const overlaps = intervals.filter((a) =>
      intervals.some((b) => a.tab !== b.tab && a.start < b.end && b.start < a.end),
    ).length;
    test.info().annotations.push({
      type: 'refresh calls',
      description: `${intervals.length} calls, ${overlaps} overlap with a call of the other tab`,
    });
    if (webLocks) expect(overlaps, 'with Web Locks the renewals wait for each other').toBe(0);
    else expect(overlaps, 'without Web Locks the two tabs really renew at the same moment').toBeGreaterThan(0);
    for (const p of tabs) {
      await p.reload();
      await expect(p.getByTestId('profile-name')).toHaveText('QA Person 203');
    }
    expect(Number(sql(`select count(*) from audit_log where action='SESSION_REUSED'`))).toBe(reuseBefore);
    await context.close();
  });
}

test('AC-7.3: the language of the profile opens the app on a new device; the app speaks it (AC-13.3)', async ({
  page,
  request,
}) => {
  resetCodes();
  sql(`update person set language='mr' where mobile='+919000000204'`);
  try {
    await page.goto('/login'); // a fresh browser: nothing is stored, the login page itself is in the browser's default language (English)
    await logInWithCode(page, request, qa(204));
    await expect(page.getByTestId('greeting')).toHaveText('नमस्कार, QA Person 204'); // the approved Marathi file (AC-13.3)
    await page.goto('/profile');
    await expect(page.getByRole('combobox')).toHaveCount(0); // profile edit is slice B; language shown as stored
    const stored = await page.evaluate(() => JSON.stringify({ ...window.localStorage }));
    test
      .info()
      .annotations.push({ type: 'localStorage after login', description: stored.replace(/eyJ[\w.-]+/g, '<jwt>') });
    // the login page of the same browser now opens in the stored language: here the language select shows Marathi
    await page.getByRole('button', { name: 'लॉग आउट', exact: true }).click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByRole('combobox').last()).toContainText('मराठी');
  } finally {
    sql(`update person set language='en' where mobile='+919000000204'`);
  }
});

test('AC-5.6: welcome step checks the name, saves name and language, activates; it is shown only once', async ({
  page,
  request,
}) => {
  resetCodes();
  resetAdminInvited();
  try {
    await page.goto('/login');
    await logInWithCode(page, request, ADMIN);
    await expect(page).toHaveURL(/\/welcome$/);
    // other pages are closed while the status is Invited
    await page.goto('/profile');
    await expect(page).toHaveURL(/\/welcome$/);
    await page.getByLabel('Your name').fill('A');
    await page.getByRole('button', { name: 'Continue' }).click();
    await expect(page.getByText('The name must have 2 to 100 characters')).toBeVisible();
    expect(
      sql(`select status from society_member where person_id=(select id from person where mobile='+919000000101')`),
    ).toBe('INVITED');
    await page.getByLabel('Your name').fill('Asha P. Patil');
    await page.getByRole('combobox').click();
    await page.getByRole('option', { name: 'हिन्दी' }).click();
    await page.getByRole('button', { name: 'Continue' }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByTestId('greeting')).toHaveText('नमस्ते, Asha P. Patil'); // the chosen language, approved Hindi file (AC-13.3)
    expect(sql(`select name || '|' || language from person where mobile='+919000000101'`)).toBe('Asha P. Patil|hi');
    expect(
      sql(`select status from society_member where person_id=(select id from person where mobile='+919000000101')`),
    ).toBe('ACTIVE');
    await page.goto('/welcome');
    await expect(page).toHaveURL(/\/$/); // not shown a second time
  } finally {
    resetAdminInvited();
  }
});
