import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { APIRequestContext, Browser, Page } from '@playwright/test';
import { setUpBillingAndGenerate } from './billing-world';
import { clearLoginLimits, sql } from './db';
import { expect, fitsTheWidth, logInAsAdmin, logInWithCode, test } from './support';

/**
 * Developer F-010 T-END (design 9.1, the one Playwright flow of the feature): the Treasurer sends the dues reminder of BL-102 from the
 * flat account (S-40); the owner Bela Joshi sees it in her inbox, opens it, presses "Open" and lands on "My dues", which shows the same
 * figure as the message; the tenant Vikram Shah (moved in on the 1st of this month) sees his own, smaller amount, never the owner's
 * (BL-102 has opening dues of 1,500.00 that only the owner sees). Also the screens T-END changed, at 1280 and 390 px in en, hi and mr:
 * S-40 (wider recipients column) and S-39 (the type cell is a visible link, reached with the keyboard). Starts and leaves billing
 * and notifications empty; no fixed waits.
 */
const DIR = process.env.E2E_SCREENSHOT_DIR ?? path.resolve(import.meta.dirname, '../e2e-screenshots');
const BL102 = 'b2000000-0000-4000-8000-000000000002';
const RAW_KEY = /\b(sendReminder|notificationLog|notifications|myDues|deliveryReason)\.[a-zA-Z.]+\b/;
const TREASURER = { mobile: '9000000705', digits: '919000000705' };
const OWNER = { mobile: '9000000702', digits: '919000000702' };
const TENANT = { mobile: '9000000703', digits: '919000000703' };
const reset = () =>
  sql(`
    DELETE FROM delivery_attempt; DELETE FROM delivery; DELETE FROM inbox_item; DELETE FROM notification; DELETE FROM notification_request;
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM refresh_token; DELETE FROM login_session; DELETE FROM login_code;
    DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile LIKE '+91900000070_');
    DELETE FROM person WHERE mobile LIKE '+91900000070_';
    UPDATE person SET language = 'en' WHERE mobile = '+919000000101';
  `);

/** A Treasurer of the society, only for this spec (removed again by `reset`). */
const TREASURER_SQL = `
  INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, language)
  VALUES ('b3000000-0000-4000-8000-000000000005', now(), 'e2e-seed', now(), 'e2e-seed', 0, 'Tara Treasurer', '+919000000705', 'en')
  ON CONFLICT DO NOTHING;
  INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status,
                              invited_by, invited_at, invite_expires_at, activated_at, roles_follow_links)
  SELECT 'b4000000-0000-4000-8000-000000000005', (SELECT id FROM society ORDER BY created_at LIMIT 1), now(), 'e2e-seed', now(), 'e2e-seed', 0,
         'b3000000-0000-4000-8000-000000000005', ARRAY['TREASURER']::varchar[], 'ACTIVE', NULL, now(), now() + interval '30 days', now(), false
  ON CONFLICT DO NOTHING;
`;

/** Opening dues of 1,500.00 for BL-102 (due on the 1st of last month): the owner sees them, the tenant who moved in later does not. */
const OPENING_SQL = `
  INSERT INTO opening_balance_setup (id, society_id, created_at, created_by, updated_at, updated_by, as_on)
    SELECT gen_random_uuid(), society_id, now(), 'dev', now(), 'dev', (date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata') - interval '1 month')::date
    FROM flat WHERE id = '${BL102}';
  INSERT INTO opening_balance (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, amount)
    SELECT 'e1000000-0000-4000-8000-000000000002', society_id, now(), 'dev', now(), 'dev', id, 'DUES', 1500.00 FROM flat WHERE id = '${BL102}';
  INSERT INTO flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, opening_balance_id, due_date, charges, outstanding)
    SELECT gen_random_uuid(), society_id, now(), 'dev', now(), 'dev', id, 'OPENING', 'e1000000-0000-4000-8000-000000000002',
           (date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata') - interval '1 month')::date, 1500.00, 1500.00 FROM flat WHERE id = '${BL102}';
`;

test.describe.configure({ mode: 'serial' });
test.beforeAll(() => {
  reset();
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-billing.sql'), 'utf8'));
  sql(TREASURER_SQL);
});
test.afterAll(reset);

/** A new browser window logged in as this person (welcome step passed if shown); ends on the home page. */
async function logIn(browser: Browser, request: APIRequestContext, who: { mobile: string; digits: string }) {
  const context = await browser.newContext({ baseURL: process.env.E2E_WEB_URL ?? 'http://localhost:3000' });
  const page = await context.newPage();
  clearLoginLimits();
  await page.goto('/login');
  await logInWithCode(page, request, who);
  const next = page.getByTestId('greeting').or(page.getByRole('button', { name: 'Continue' }));
  await expect(next).toBeVisible();
  if (await page.getByRole('button', { name: 'Continue' }).isVisible())
    await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page.getByTestId('greeting')).toBeVisible();
  return page;
}

async function setLanguage(page: Page, mobile: string, code: string) {
  sql(`UPDATE person SET language = '${code}' WHERE mobile = '+91${mobile}'`);
  await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
}

/** No raw text key, nothing wider than the window, a screenshot at 1280 and 390 px. */
async function check(page: Page, name: string) {
  await expect(page.locator('body')).not.toContainText(RAW_KEY);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
    await expect.poll(() => fitsTheWidth(page), { message: `${name} fits ${width} px` }).toBe(true);
    await page.screenshot({ path: path.join(DIR, `${name}-${width}.png`), fullPage: true });
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

/** The amount of the first sentence of a dues reminder: "... are ₹2,500.00." */
const amountOf = (text: string) => text.match(/ are (₹[\d,]+\.\d{2})\./)?.[1];

test('T-END flow: the Treasurer sends a reminder; the owner opens it and lands on My dues; the tenant sees his own amount', async ({
  page,
  request,
  browser,
}) => {
  test.setTimeout(400_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);
  sql(OPENING_SQL);

  // the Treasurer: S-40 from the flat account (en, hi, mr at 1280 and 390 px before the send), then the send
  const treasurer = await logIn(browser, request, TREASURER);
  for (const lang of ['hi', 'mr', 'en']) {
    await setLanguage(treasurer, TREASURER.mobile, lang);
    await treasurer.goto(`/dues/${BL102}`);
    await treasurer
      .getByRole('button', {
        name: lang === 'en' ? /^Send reminder$/ : lang === 'hi' ? /^रिमाइंडर भेजें$/ : /^आठवण पाठवा$/,
      })
      .click();
    const people = treasurer.getByRole('alertdialog').getByTestId('reminder-recipients');
    await expect(people).toContainText('Bela Joshi');
    await expect(people).toContainText('Vikram Shah');
    await check(treasurer, `S-F010end-S40-${lang}`);
    if (lang !== 'en') await treasurer.keyboard.press('Escape');
  }
  const dialog = treasurer.getByRole('alertdialog');
  const ownerAmount = amountOf((await dialog.getByTestId('reminder-text-en').textContent()) ?? '');
  expect(ownerAmount, 'the committee figure of the flat').toBeTruthy();
  await dialog.getByRole('button', { name: 'Send reminder', exact: true }).click();
  await expect(treasurer.getByTestId('reminder-sent')).toHaveText('Reminder sent to 2 people');
  expect(
    Number(sql(`SELECT count(*) FROM notification_request WHERE type = 'DUES_REMINDER' AND flat_id = '${BL102}'`)),
  ).toBe(1);

  // S-39 for the Treasurer (money Categories): the type cell is a visible link, reached and used with the keyboard
  for (const lang of ['hi', 'mr', 'en']) {
    await setLanguage(treasurer, TREASURER.mobile, lang);
    await treasurer.goto('/notification-log');
    await expect(
      treasurer
        .getByRole('link', { name: /Bela Joshi/ })
        .filter({ visible: true })
        .first(),
    ).toBeVisible();
    await check(treasurer, `S-F010end-S39-${lang}`);
  }
  const typeLink = treasurer
    .getByRole('link', { name: 'Open log entry: Dues reminder for Bela Joshi' })
    .filter({ visible: true })
    .first();
  await expect(typeLink).toHaveCSS('text-decoration-line', 'underline');
  await typeLink.focus();
  await expect(typeLink).toBeFocused();
  await treasurer.keyboard.press('Enter');
  await expect(treasurer).toHaveURL(/\/notification-log\/[0-9a-f-]{36}$/);
  await expect(treasurer.locator('body')).toContainText('Bela Joshi');
  await treasurer.context().close();

  // the owner: the reminder in her inbox, "Open" leads to My dues with the same figure
  const owner = await logIn(browser, request, OWNER);
  await owner.goto('/notifications');
  await owner.getByRole('link', { name: 'Open notification: Dues reminder for BL-102' }).click();
  await expect(owner.locator('body')).toContainText(`the maintenance dues of flat BL-102 are ${ownerAmount}.`);
  await owner.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(owner).toHaveURL(/\/my-dues$/);
  await expect(owner.getByTestId('my-dues-BL-102').getByTestId('my-total')).toHaveText(ownerAmount!);
  await check(owner, 'S-F010end-owner-my-dues-en');
  await owner.context().close();

  // the tenant: his own, smaller amount (no opening dues), the same as his My dues; never the owner's figure
  const tenant = await logIn(browser, request, TENANT);
  await tenant.goto('/notifications');
  await tenant.getByRole('link', { name: 'Open notification: Dues reminder for BL-102' }).click();
  // tester (T-END re-check, CI 51005655909): wait for the details page itself; the inbox list shows the same words in its preview,
  // so checking `main` alone could pass on the list and the text was then read while the details were still loading
  await expect(tenant).toHaveURL(/\/notifications\/[0-9a-f-]{36}$/);
  await expect(tenant.getByTestId('inbox-item-body')).toContainText(
    /the maintenance dues of flat BL-102 are ₹[\d,]+\.\d{2}\./,
  );
  const tenantText = (await tenant.locator('main').textContent()) ?? '';
  const tenantAmount = amountOf(tenantText);
  expect(tenantAmount, 'the tenant figure').toBeTruthy();
  expect(tenantAmount).not.toBe(ownerAmount);
  expect(tenantText).not.toContain(ownerAmount!);
  expect(tenantText).not.toContain('1,500.00');
  await tenant.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(tenant.getByTestId('my-dues-BL-102').getByTestId('my-total')).toHaveText(tenantAmount!);
  await expect(tenant.locator('body')).not.toContainText(ownerAmount!);
  await check(tenant, 'S-F010end-tenant-my-dues-en');
  await tenant.context().close();

  // S-39 shows the SEC-7 reason in every language. Display only: the tenant's e-mail Delivery is marked NO_LONGER_LINKED by SQL here;
  // that the worker really skips such a Delivery is proven by MoneyDeliveryLinkIT and MoneySecurityTesterIT.sec7_…
  sql(
    `UPDATE delivery SET reason = 'NO_LONGER_LINKED' WHERE channel = 'EMAIL' AND status = 'SKIPPED' ` +
      `AND recipient_member_id = 'b4000000-0000-4000-8000-000000000003' ` +
      `AND notification_id IN (SELECT id FROM notification WHERE type = 'DUES_REMINDER')`,
  );
  const again = await logIn(browser, request, TREASURER);
  const labels: Record<string, string> = {
    en: 'No longer linked to the flat',
    hi: 'अब फ़्लैट से जुड़े नहीं',
    mr: 'आता फ्लॅटशी जोडलेले नाही',
  };
  for (const lang of ['en', 'hi', 'mr']) {
    await setLanguage(again, TREASURER.mobile, lang);
    await again.goto('/notification-log');
    await expect(again.getByText(labels[lang]!, { exact: false }).filter({ visible: true }).first()).toBeVisible();
    await check(again, `S-F010end-S39-no-longer-linked-${lang}`);
  }
  await again.context().close();
});
