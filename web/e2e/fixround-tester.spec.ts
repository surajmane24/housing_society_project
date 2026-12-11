import type { APIRequestContext, Page } from '@playwright/test';
import { sql } from './db';
import { API, expect, knownMailIds, newLoginCode, shot, test } from './support';

/**
 * Tester, F-002 fix round: what a PERSON sees (design 14.2, 14.3, 14.8 FR-8). Two browser windows with their own codes,
 * "Send again", a code typed on the other window, a stranger who asks for codes in between, a reload on the code screen,
 * the limit for wrong codes (honest person, known and unknown numbers), and the waiting-time texts at their edges.
 * Written from the design text, independent of fixround.spec.ts. Runs after the other specs; every test starts with
 * empty login codes and empty wrong-code records.
 */
const alert = (page: Page) => page.locator('[role=alert]:not(#__next-route-announcer__)');
const digitsOf = (mobile: string) => `91${mobile}`;
const clearLimits = () => sql('delete from login_code; delete from login_failure');
/** Makes every open code older, so the 60 seconds between two requests are over; the codes stay usable. */
const ageCodes = () =>
  sql(
    `update login_code set created_at = created_at - interval '2 minutes', expires_at = expires_at - interval '2 minutes'`,
  );
const failures = () => Number(sql('select count(*) from login_failure'));

async function askOnScreen(page: Page, request: APIRequestContext, mobile: string): Promise<string> {
  const known = await knownMailIds(request, digitsOf(mobile));
  await page.getByLabel('Mobile number').fill(mobile);
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  return newLoginCode(request, digitsOf(mobile), known);
}
async function typeCode(page: Page, code: string) {
  await page.getByLabel('Code', { exact: true }).fill(code);
  await page.getByRole('button', { name: 'Log in' }).click();
}
const wrongOf = (code: string) => (code === '000000' ? '000001' : '000000');

/** Raw API calls from the test process (127.0.0.1), for the strangers and for the limit tests. */
async function otp(request: APIRequestContext, mobile: string, base = API, headers: Record<string, string> = {}) {
  const r = await request.post(`${base}/api/v1/auth/otp`, { data: { mobile }, headers });
  return { status: r.status(), body: (await r.json()) as Record<string, unknown>, headers: r.headers() };
}
async function login(
  request: APIRequestContext,
  data: Record<string, unknown>,
  base = API,
  headers: Record<string, string> = {},
) {
  const r = await request.post(`${base}/api/v1/auth/login`, { data: { client: 'WEB', ...data }, headers });
  return { status: r.status(), body: (await r.json()) as Record<string, unknown>, headers: r.headers() };
}
/** Replaces what must differ between two answers (ids of the request, the wait) so whole answers can be compared. */
const shape = (b: Record<string, unknown>) =>
  Object.fromEntries(
    Object.entries(b).filter(([k]) => !['requestId', 'retryAfterSeconds', 'instance', 'timestamp'].includes(k)),
  );

test.describe.configure({ mode: 'serial' });

test('two windows, each with its own code: both work, the code of the other window is a wrong try', async ({
  browser,
  request,
}) => {
  clearLimits();
  const c1 = await browser.newContext();
  const c2 = await browser.newContext();
  const w1 = await c1.newPage();
  const w2 = await c2.newPage();
  await w1.goto('/login');
  await w2.goto('/login');
  const codeA = await askOnScreen(w1, request, '9000000203');
  ageCodes();
  const codeB = await askOnScreen(w2, request, '9000000203');
  expect(codeA).not.toBe(codeB);

  // the code of window 2 typed on window 1 uses one try of window 1 only
  await typeCode(w1, codeB);
  await expect(alert(w1)).toHaveText('Wrong code. Tries left: 4.');
  // and the other way round on window 2
  await typeCode(w2, codeA);
  await expect(alert(w2)).toHaveText('Wrong code. Tries left: 4.');

  // each window still logs in with its own code
  await typeCode(w1, codeA);
  await expect(w1).not.toHaveURL(/\/login(\?|$)/);
  await typeCode(w2, codeB);
  await expect(w2).not.toHaveURL(/\/login(\?|$)/);
  await expect(w1.getByText('QA Person 203')).toBeVisible();
  await expect(w2.getByText('QA Person 203')).toBeVisible();
  await c1.close();
  await c2.close();
});

test('"Send again": the new code works, the old one is a wrong try on this screen', async ({ page, request }) => {
  clearLimits();
  await page.clock.install();
  await page.goto('/login');
  const codeA = await askOnScreen(page, request, '9000000204');
  const again = page.getByRole('button', { name: /Send again/ });
  await expect(again).toBeDisabled();
  ageCodes();
  await page.clock.fastForward(61_000);
  await expect(again).toBeEnabled();
  const known = await knownMailIds(request, digitsOf('9000000204'));
  await again.click();
  const codeC = await newLoginCode(request, digitsOf('9000000204'), known);
  expect(codeC).not.toBe(codeA);
  await typeCode(page, codeA);
  await expect(alert(page)).toHaveText('Wrong code. Tries left: 4.');
  await typeCode(page, codeC);
  await expect(page).not.toHaveURL(/\/login(\?|$)/);
});

test('a stranger who asks for codes and sends codes without the id does not break the person’s code', async ({
  page,
  request,
}) => {
  clearLimits();
  await page.goto('/login');
  const codeA = await askOnScreen(page, request, '9000000205');

  // the stranger asks again (after the 60 seconds) and sends five wrong codes without the id, then with a made-up id
  ageCodes();
  const stranger = await otp(request, '9000000205');
  expect(stranger.status).toBe(202);
  for (let i = 0; i < 6; i++) {
    const noId = await login(request, { mobile: '9000000205', code: wrongOf(codeA) });
    expect(noId.status).toBe(400);
    expect(noId.body.code).toBe('VALIDATION_FAILED');
    const fake = await login(request, {
      mobile: '9000000205',
      code: wrongOf(codeA),
      codeRequestId: '0a1b2c3d-1111-4222-8333-444455556666',
    });
    expect(fake.status).toBe(400);
    expect(fake.body.code).toBe('OTP_NOT_VALID');
  }
  expect(failures()).toBe(0);

  // the person's own tries are untouched, and the code still works
  await typeCode(page, wrongOf(codeA));
  await expect(alert(page)).toHaveText('Wrong code. Tries left: 4.');
  await typeCode(page, codeA);
  await expect(page).not.toHaveURL(/\/login(\?|$)/);
});

test('a reload on the code screen shows the number screen; asking again works after the wait', async ({
  page,
  request,
}) => {
  clearLimits();
  await page.goto('/login');
  await askOnScreen(page, request, '9000000206');
  await page.reload();
  await expect(page.getByLabel('Mobile number')).toBeVisible();
  await expect(page.getByTestId('code-sent-to')).toHaveCount(0);
  await expect(page.getByTestId('several-codes-hint')).toHaveCount(0);
  // asking at once: still the 60 seconds
  await page.getByLabel('Mobile number').fill('9000000206');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(alert(page)).toHaveText(/Please wait (5|10|15|20|25|30|35|40|45|50|55|60) seconds before you ask/);
  // the id is not kept anywhere in the browser
  const stored = await page.evaluate(() => JSON.stringify([{ ...localStorage }, { ...sessionStorage }, location.href]));
  expect(stored).not.toMatch(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/);
  ageCodes();
  const code = await askOnScreen(page, request, '9000000206');
  await typeCode(page, code);
  await expect(page).not.toHaveURL(/\/login(\?|$)/);
});

test.describe('the limit for wrong codes from one connection', () => {
  const KNOWN = '9000000201';
  const UNKNOWN = '9000000450';

  /** Sends wrong codes on made-up numbers from this process until `target` are counted (5 tries a number). */
  async function exhaust(request: APIRequestContext, target: number, base = API) {
    for (let n = 401; failures() < target; n++) {
      const asked = await otp(request, `9000000${n}`, base);
      expect(asked.status).toBe(202);
      for (let i = 0; i < 5 && failures() < target; i++) {
        const r = await login(
          request,
          { mobile: `9000000${n}`, code: '000000', codeRequestId: asked.body.codeRequestId },
          base,
        );
        expect(r.status).toBe(400);
      }
    }
  }

  test('OTP_NOT_VALID answers are not counted, however many', async ({ request }) => {
    clearLimits();
    for (let i = 0; i < 40; i++) {
      const r = await login(request, {
        mobile: KNOWN,
        code: '123456',
        codeRequestId: `0a1b2c3d-1111-4222-8333-${String(i).padStart(12, '0')}`,
      });
      expect(r.status).toBe(400);
      expect(r.body.code).toBe('OTP_NOT_VALID');
    }
    expect(failures()).toBe(0);
  });

  test('over the limit: right code refused, known and unknown numbers give the same answers, spoofed header does not help', async ({
    request,
  }) => {
    clearLimits();
    const known = await knownMailIds(request, digitsOf(KNOWN));
    const askedKnown = await otp(request, KNOWN);
    const code = await newLoginCode(request, digitsOf(KNOWN), known);
    const askedUnknown = await otp(request, UNKNOWN);
    expect(askedKnown.status).toBe(202);
    expect(askedUnknown.status).toBe(202);
    // an id that is no longer usable is "not valid", not "too many", whatever the limit
    const deadKnown = await login(request, {
      mobile: KNOWN,
      code,
      codeRequestId: '0a1b2c3d-1111-4222-8333-000000000001',
    });
    const deadUnknown = await login(request, {
      mobile: UNKNOWN,
      code,
      codeRequestId: '0a1b2c3d-1111-4222-8333-000000000002',
    });
    expect(shape(deadKnown.body)).toEqual(shape(deadUnknown.body));

    await exhaust(request, 20);
    expect(failures()).toBe(20);

    const rightKnown = await login(request, { mobile: KNOWN, code, codeRequestId: askedKnown.body.codeRequestId });
    const rightUnknown = await login(request, {
      mobile: UNKNOWN,
      code,
      codeRequestId: askedUnknown.body.codeRequestId,
    });
    expect(rightKnown.status).toBe(429);
    expect(rightKnown.body.code).toBe('TOO_MANY_WRONG_CODES');
    expect(rightUnknown.status).toBe(429);
    expect(shape(rightKnown.body)).toEqual(shape(rightUnknown.body));
    const wait = Number(rightKnown.body.retryAfterSeconds);
    expect(wait).toBeGreaterThan(3000);
    expect(wait).toBeLessThanOrEqual(3600);
    expect(rightKnown.headers['retry-after']).toBe(String(wait));

    // a new code is refused for known, deactivated-like and unknown numbers the same way
    const o1 = await otp(request, KNOWN);
    const o2 = await otp(request, UNKNOWN);
    const o3 = await otp(request, '9000000202');
    for (const o of [o1, o2, o3]) expect(o.status).toBe(429);
    expect(o1.body.code).toBe('TOO_MANY_WRONG_CODES');
    expect(shape(o1.body)).toEqual(shape(o2.body));
    expect(shape(o1.body)).toEqual(shape(o3.body));

    // a dead id is still "not valid" and not counted
    const dead = await login(request, { mobile: KNOWN, code, codeRequestId: '0a1b2c3d-1111-4222-8333-000000000003' });
    expect(dead.body.code).toBe('OTP_NOT_VALID');
    expect(failures()).toBe(20);

    // a forwarded address in a header is not believed
    const spoof = await login(request, { mobile: KNOWN, code, codeRequestId: askedKnown.body.codeRequestId }, API, {
      'X-Forwarded-For': '203.0.113.77',
      Forwarded: 'for=203.0.113.78',
      'X-Real-IP': '203.0.113.79',
    });
    expect(spoof.status).toBe(429);

    // "mobile data": the same, still valid code from another address (IPv4 loopback; the test calls itself come from the IPv6 loopback) logs in
    const other = await login(
      request,
      { mobile: KNOWN, code, codeRequestId: askedKnown.body.codeRequestId },
      'http://127.0.0.1:8080',
    );
    expect(other.status).toBe(200);
    test.info().annotations.push({ type: 'other-address', description: `status ${other.status} from 127.0.0.1` });
  });

  test('60 parallel wrong codes: exactly 20 are counted, the rest refused', async ({ request }) => {
    clearLimits();
    const ids: { n: number; id: unknown }[] = [];
    for (let n = 411; n < 423; n++) {
      const a = await otp(request, `9000000${n}`);
      ids.push({ n, id: a.body.codeRequestId });
    }
    const calls = ids.flatMap(({ n, id }) =>
      Array.from({ length: 5 }, () => login(request, { mobile: `9000000${n}`, code: '000000', codeRequestId: id })),
    );
    const results = await Promise.all(calls);
    const incorrect = results.filter((r) => r.status === 400).length;
    const refused = results.filter((r) => r.status === 429).length;
    expect(incorrect + refused).toBe(60);
    expect(incorrect).toBe(20);
    expect(failures()).toBe(20);
  });

  test('the honest person: right code refused with the new text, and it works again when the hour is over', async ({
    page,
    request,
  }) => {
    clearLimits();
    await page.goto('/login');
    const code = await askOnScreen(page, request, KNOWN);
    await exhaust(request, 20);
    await typeCode(page, code);
    await expect(alert(page)).toContainText('Too many wrong codes came from your internet connection');
    await expect(alert(page)).not.toContainText('Before you ask for a new code');
    // the person is not told a number of tries and not "wrong code"
    await expect(alert(page)).not.toContainText('Tries left');
    // after the hour (records older), the same code still works on the same screen (it lives 5 minutes)
    sql(`update login_failure set created_at = now() - interval '61 minutes'`);
    await typeCode(page, code);
    await expect(page).not.toHaveURL(/\/login(\?|$)/);
    clearLimits();
  });
});

test.describe('waiting-time texts on the web screen, edge values (design 14.8 FR-8)', () => {
  const cases: [number, string][] = [
    [59, '60 seconds'],
    [60, '60 seconds'],
    [90, '90 seconds'],
    [91, '2 minutes'],
    [89 * 60, '89 minutes'],
    [90 * 60, '90 minutes'],
    [91 * 60, 'about 2 hours'],
    [23 * 3600, 'about 23 hours'],
    [81419, 'about 23 hours'],
  ];
  for (const [seconds, text] of cases) {
    test(`${seconds} s reads "${text}" for both limits`, async ({ page }) => {
      clearLimits();
      let code = 'RATE_LIMITED';
      await page.route('**/api/v1/auth/otp', async (route) => {
        const cors = {
          'access-control-allow-origin': 'http://localhost:3000',
          'access-control-allow-credentials': 'true',
        };
        if (route.request().method() === 'OPTIONS')
          return route.fulfill({
            status: 204,
            headers: { ...cors, 'access-control-allow-headers': '*', 'access-control-allow-methods': 'POST' },
          });
        return route.fulfill({
          status: 429,
          headers: { ...cors, 'content-type': 'application/problem+json' },
          body: JSON.stringify({ status: 429, code, title: code, type: 'urn:x', retryAfterSeconds: seconds }),
        });
      });
      await page.goto('/login');
      await page.getByLabel('Mobile number').fill('9000000201');
      await page.getByRole('button', { name: 'Send code' }).click();
      await expect(alert(page)).toContainText(`Please wait ${text} before you ask for a new code.`);
      code = 'TOO_MANY_WRONG_CODES';
      await page.getByRole('button', { name: 'Send code' }).click();
      await expect(alert(page)).toContainText(`try again in ${text}, or use another connection`);
      if (seconds === 91 * 60) await shot(page, 'fr-tester-wait-hours');
    });
  }
});

test.describe('a 429 on the renewal does not sign the person out (design 14.4, FR-4 client)', () => {
  const cors = { 'access-control-allow-origin': 'http://localhost:3000', 'access-control-allow-credentials': 'true' };

  test('one 429: the client waits and renews once more, the person stays logged in', async ({ page, request }) => {
    // F-002/BUG-3: Chrome's navigator.locks hands the Lock object to the renewal, which then skips the retry. Remove this line when fixed.
    test.fail(true, 'F-002/BUG-3: no renewal after the wait on the web');
    clearLimits();
    await page.goto('/login');
    await askOnScreen(page, request, '9000000201').then((c) => typeCode(page, c));
    await expect(page).not.toHaveURL(/\/login(\?|$)/);
    let refused = 0;
    await page.route('**/api/v1/auth/refresh', async (route) => {
      if (route.request().method() === 'OPTIONS')
        return route.fulfill({
          status: 204,
          headers: { ...cors, 'access-control-allow-headers': '*', 'access-control-allow-methods': 'POST' },
        });
      if (refused++ === 0)
        return route.fulfill({
          status: 429,
          headers: { ...cors, 'content-type': 'application/problem+json' },
          body: JSON.stringify({ status: 429, code: 'RATE_LIMITED', title: 'x', type: 'urn:x', retryAfterSeconds: 1 }),
        });
      return route.continue();
    });
    await page.reload();
    await expect(page.getByText('QA Person 201')).toBeVisible({ timeout: 15_000 });
    await expect(page).not.toHaveURL(/\/login/);
    expect(refused).toBeGreaterThanOrEqual(2);
  });

  test('two 429 in a row: "cannot be reached, you are not logged out" and the cookie is kept', async ({
    page,
    request,
    context,
  }) => {
    clearLimits();
    await page.goto('/login');
    await askOnScreen(page, request, '9000000201').then((c) => typeCode(page, c));
    await expect(page).not.toHaveURL(/\/login(\?|$)/);
    const before = (await context.cookies()).find((c) => c.httpOnly)?.value;
    await page.route('**/api/v1/auth/refresh', async (route) => {
      if (route.request().method() === 'OPTIONS')
        return route.fulfill({
          status: 204,
          headers: { ...cors, 'access-control-allow-headers': '*', 'access-control-allow-methods': 'POST' },
        });
      return route.fulfill({
        status: 429,
        headers: { ...cors, 'content-type': 'application/problem+json' },
        body: JSON.stringify({ status: 429, code: 'RATE_LIMITED', title: 'x', type: 'urn:x', retryAfterSeconds: 1 }),
      });
    });
    await page.reload();
    await expect(page.getByText('You are not logged out')).toBeVisible({ timeout: 20_000 });
    expect((await context.cookies()).find((c) => c.httpOnly)?.value).toBe(before);
    await page.unroute('**/api/v1/auth/refresh');
    await page.getByRole('button', { name: 'Try again' }).click();
    await expect(page.getByText('QA Person 201')).toBeVisible({ timeout: 15_000 });
  });
});
