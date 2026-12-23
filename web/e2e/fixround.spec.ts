import type { Page } from '@playwright/test';
import { sql } from './db';
import { API, expect, test, knownMailIds, newLoginCode, shot } from './support';

/**
 * Fix round of slice A (FR-1, FR-2, FR-8): the code screen with its hint, too many wrong codes from one connection, and
 * the waiting-time texts. Also writes the screenshots of these states at 1280 and 390 px. Runs after the other specs on the
 * same stack and test database; the wrong codes come from the browser itself, so they count for the same network address
 * as the clicks of the test.
 */
const alert = (page: Page) => page.locator('[role=alert]:not(#__next-route-announcer__)');

function resetLimits() {
  sql('delete from login_code; delete from login_failure');
}

/** Sends `count` wrong codes from this browser, five on each of several numbers (a number allows five tries). */
async function wrongCodesFromBrowser(page: Page, count: number) {
  await page.evaluate(
    async ({ total, api }) => {
      const post = (path: string, body: unknown) =>
        // eslint-disable-next-line no-restricted-globals -- a browser test sends the raw calls on purpose, from the page itself
        fetch(`${api}/api/v1/auth/${path}`, {
          method: 'POST',
          headers: { 'content-type': 'application/json' },
          body: JSON.stringify(body),
        });
      let sent = 0;
      for (let n = 301; sent < total; n++) {
        const asked = await post('otp', { mobile: `9000000${n}` });
        const { codeRequestId } = (await asked.json()) as { codeRequestId: string };
        for (let i = 0; i < 5 && sent < total; i++, sent++) {
          const r = await post('login', { codeRequestId, mobile: `9000000${n}`, code: '000000', client: 'WEB' });
          // the chance that 000000 is the real code is one in a million; 400 = wrong code counted
          if (r.status !== 400) throw new Error(`unexpected status ${r.status} for a wrong code`);
        }
      }
    },
    { total: count, api: API },
  );
}

test.describe.configure({ mode: 'serial' });

test('FR-1: the code screen always shows the hint about several codes', async ({ page }) => {
  resetLimits();
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill('9000000201');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  await expect(page.getByTestId('several-codes-hint')).toHaveText(
    'Got more than one code? Use the one you asked for on this screen.',
  );
  await shot(page, 'fr-code-screen-hint');
});

test('FR-8: the waiting time after a second code request is in seconds, rounded up to 5', async ({ page }) => {
  resetLimits();
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill('9000000201');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  await page.getByRole('button', { name: 'Change number' }).click();
  await page.getByLabel('Mobile number').fill('9000000201');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(alert(page)).toHaveText(
    /Please wait (5|10|15|20|25|30|35|40|45|50|55|60) seconds before you ask for a new code\./,
  );
  await shot(page, 'fr-wait-seconds');
});

test('FR-2, FR-8: 20 wrong codes from the connection refuse the right code and a new request, and say how long to wait', async ({
  page,
  request,
}) => {
  resetLimits();
  const digits = '919000000202';
  const known = await knownMailIds(request, digits);
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill('9000000202');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  const code = await newLoginCode(request, digits, known);

  await wrongCodesFromBrowser(page, 20);

  // the right code is refused as well, and the message says what to do
  await page.getByLabel('Code', { exact: true }).fill(code);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(alert(page)).toContainText('Too many wrong codes came from your internet connection');
  await expect(alert(page)).toContainText(/try again in (59|60) minutes, or use another connection/);
  await expect(alert(page)).toContainText('mobile data instead of Wi-Fi');
  await expect(page).toHaveURL(/\/login/);
  await shot(page, 'fr-too-many-wrong-codes-code-screen');

  // a new code is not sent either
  await page.getByRole('button', { name: 'Change number' }).click();
  await page.getByLabel('Mobile number').fill('9000000202');
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(alert(page)).toContainText('Too many wrong codes came from your internet connection');
  await shot(page, 'fr-too-many-wrong-codes-number-screen');

  // ten minutes later in the records: the wait is about 50 minutes
  sql(`update login_failure set created_at = now() - interval '10 minutes'`);
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(alert(page)).toContainText(/try again in (49|50) minutes/);
  await shot(page, 'fr-wait-minutes');

  // the limit is over after the hour: the person logs in with a new code
  sql(`update login_failure set created_at = now() - interval '61 minutes'`);
  // the first code is older than the 60 seconds between two requests
  sql(
    `update login_code set created_at = created_at - interval '2 minutes', expires_at = expires_at - interval '2 minutes'`,
  );
  const before = await knownMailIds(request, digits);
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  const fresh = await newLoginCode(request, digits, before);
  await page.getByLabel('Code', { exact: true }).fill(fresh);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page).not.toHaveURL(/\/login(\?|$)/);
  resetLimits();
});
