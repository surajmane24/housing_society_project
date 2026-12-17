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
