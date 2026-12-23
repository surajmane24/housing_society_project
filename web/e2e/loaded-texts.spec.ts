import { expect, logInAsAdmin, SCREENSHOTS_F003, shot, test } from './support';
import { sql } from './db';

/**
 * F-003 AC-13.3: the approved Hindi and Marathi texts are loaded. The home page of the first admin (S-4) is shown in each
 * language (the language of the person decides it, AC-7.3), at 1280 and 390 px. Run it alone with E2E_SCREENSHOT_DIR set to
 * the screenshots folder of F-003 to keep the pictures.
 */
for (const [code, name, hello] of [
  ['hi', 'हिन्दी', 'नमस्ते, Asha Patil'],
  ['mr', 'मराठी', 'नमस्कार, Asha Patil'],
] as const) {
  test(`AC-13.3: the home page in ${name}`, async ({ page, request }) => {
    await logInAsAdmin(page, request);
    try {
      sql(`UPDATE person SET language = '${code}' WHERE mobile = '+919000000101'`);
      await page.reload();
      await expect(page.getByTestId('greeting')).toHaveText(hello);
      const body = await page.locator('body').innerText();
      expect(body, 'no raw translation keys on screen').not.toMatch(/\b(login|common|home|menu|roles)\.[a-zA-Z]+\b/);
      await shot(page, `T-34-home-${code}`, SCREENSHOTS_F003);
    } finally {
      sql(`UPDATE person SET language = 'en' WHERE mobile = '+919000000101'`);
      await page.evaluate(() => window.localStorage.setItem('hsp.lang', 'en'));
    }
  });
}

/** F-004 AC-14.6, F-006 AC-8.6: the billing pages are shown in Hindi and Marathi, with no raw translation key on screen. */
for (const [code, name, title] of [
  ['hi', 'हिन्दी', 'बिलिंग सेटिंग्स'],
  ['mr', 'मराठी', 'बिलिंग सेटिंग्ज'],
] as const) {
  test(`F-004 AC-14.6: the billing pages in ${name}`, async ({ page, request }) => {
    await logInAsAdmin(page, request);
    try {
      sql(`UPDATE person SET language = '${code}' WHERE mobile = '+919000000101'`);
      await page.goto('/billing/settings');
      await expect(page.getByRole('heading', { name: title })).toBeVisible();
      for (const path of [
        '/billing/settings',
        '/billing/heads',
        '/billing/heads/new',
        '/billing/runs',
        '/bills',
        '/billing/charges',
        '/billing/charges/new',
      ]) {
        await page.goto(path);
        await expect(page.getByRole('navigation', { name: /बिलिंग/ })).toBeVisible();
        if (path.endsWith('/charges/new')) await expect(page.getByTestId('charge-date')).toBeVisible();
        const body = await page.locator('body').innerText();
        expect(body, `no raw translation keys on ${path}`).not.toMatch(
          /\b(billing|menu|common|errors|validation)\.[a-zA-Z]+\b/,
        );
        await shot(page, `F004-${code}${path.replaceAll('/', '-')}`, SCREENSHOTS_F003);
      }
    } finally {
      sql(`UPDATE person SET language = 'en' WHERE mobile = '+919000000101'`);
      await page.evaluate(() => window.localStorage.setItem('hsp.lang', 'en'));
    }
  });
}

/** F-005: the payments and dues pages are shown in Hindi and Marathi, with no raw translation key on screen. */
for (const [code, name, title] of [
  ['hi', 'हिन्दी', 'बकाया राशि'],
  ['mr', 'मराठी', 'थकबाकी'],
] as const) {
  test(`F-005: the payments and dues pages in ${name}`, async ({ page, request }) => {
    await logInAsAdmin(page, request);
    try {
      sql(`UPDATE person SET language = '${code}' WHERE mobile = '+919000000101'`);
      await page.goto('/dues');
      await expect(page.getByRole('heading', { name: title })).toBeVisible();
      for (const path of ['/dues', '/payments', '/billing/opening-balances', '/billing/settings']) {
        await page.goto(path);
        await expect(page.getByRole('navigation', { name: /बिलिंग/ })).toBeVisible();
        const body = await page.locator('body').innerText();
        expect(body, `no raw translation keys on ${path}`).not.toMatch(
          /\b(billing|menu|common|errors|validation|dues|payments|opening|reminder|myDues|document)\.[a-zA-Z]+\b/,
        );
        await shot(page, `F005-${code}${path.replaceAll('/', '-')}`, SCREENSHOTS_F003);
      }
    } finally {
      sql(`UPDATE person SET language = 'en' WHERE mobile = '+919000000101'`);
      await page.evaluate(() => window.localStorage.setItem('hsp.lang', 'en'));
    }
  });
}
