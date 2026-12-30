import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { Page } from '@playwright/test';
import { recordPayment, setUpBillingAndGenerate } from './billing-world';
import { sql } from './db';
import { ADMIN, checkScreen, expect, logIn, logInAsAdmin, setLanguage, test } from './support';

/**
 * F-006 T-10: one-time charges in the browser. The admin previews and issues a charge for all flats, finds its bills, a payment settles one of
 * them, one bill and one whole charge are cancelled; the owner gets the notification and sees the bill in My bills and My dues; the tenant sees
 * the bill of his flat, the family member none. The new and changed screens at 1280 and 390 px in en, hi and mr. Starts and leaves billing and
 * notifications empty; no fixed waits.
 */
const RAW_KEY = /\b(billing|menu|common|errors|validation|myDues|notifications)\.[a-zA-Z.]+\b/;
/** A title that looks like HTML: it must be shown as typed everywhere (AC-8.5). */
const TITLE = '<b>Lift</b> & pump repair';
const SECOND = 'Terrace waterproofing';
const OWNER = { mobile: '9000000702', digits: '919000000702' };
const TENANT = { mobile: '9000000703', digits: '919000000703' };
const FAMILY = { mobile: '9000000704', digits: '919000000704' };
const LANGUAGES = ['hi', 'mr', 'en'] as const;
const reset = () =>
  sql(`
    DELETE FROM delivery_attempt; DELETE FROM delivery; DELETE FROM inbox_item; DELETE FROM notification; DELETE FROM notification_request;
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM one_time_charge; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM refresh_token; DELETE FROM login_session; DELETE FROM login_code;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile LIKE '+91900000070_');
    DELETE FROM known_device; DELETE FROM person WHERE mobile LIKE '+91900000070_';
    UPDATE person SET language = 'en' WHERE mobile = '+919000000101';
  `);

test.describe.configure({ mode: 'serial' });
test.beforeAll(() => {
  reset();
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-billing.sql'), 'utf8'));
});
test.afterAll(reset);

const check = (page: Page, name: string) => checkScreen(page, `F006-${name}`, RAW_KEY);
const count = (statement: string) => Number(sql(statement));

/** Opens `url` in hi, mr and en, waits for `ready` and checks the screen; the page ends in English. */
async function inEveryLanguage(page: Page, mobile: string, url: string, ready: string, name: string) {
  for (const lang of LANGUAGES) {
    await setLanguage(page, mobile, lang);
    await page.goto(url);
    await expect(page.getByTestId(ready).filter({ visible: true }).first()).toBeVisible();
    await check(page, `${name}-${lang}`);
  }
}

/** Fills S-43 (the texts and the amount) in English. */
async function fillCharge(page: Page, title: string, category: string, method: string, rate: string) {
  await page.goto('/billing/charges/new');
  await page.getByLabel('Title', { exact: true }).fill(title);
  await page.getByLabel('Category').selectOption(category);
  await page.getByLabel('Method').selectOption(method);
  await page.getByLabel(/^(Amount per flat|Rate per sq\.ft)/).fill(rate);
}

/** Preview, "Issue n bills", confirm; leaves the page on the details of the new charge (S-44). */
async function issue(page: Page, bills: number) {
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await page.getByRole('button', { name: `Issue ${bills} bills` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Issue', exact: true }).click();
  await expect(page.getByTestId('charge-result')).toContainText(`${bills} bills made`);
  await page.getByRole('link', { name: 'Open the charge' }).click();
  await expect(page.getByTestId('charge-title')).toBeVisible();
}

test('F-006: preview, issue, list, pay, cancel; the owner, the tenant and the family member see what they may', async ({
  page,
  request,
  browser,
}) => {
  test.setTimeout(600_000);
  const admin = ADMIN.digits.slice(2);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);

  // S-43: the form, wrong values stay on the page, and the preview saves nothing (AC-1.1 to 1.3)
  await page.goto('/billing/charges');
  await expect(page.getByText('No one-time charges yet.')).toBeVisible();
  await inEveryLanguage(page, admin, '/billing/charges/new', 'charge-date', 'S43-form');
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await expect(page.getByText('This field is required').first()).toBeVisible();
  await check(page, 'S43-errors-en');
  await fillCharge(page, TITLE, 'REPAIRS', 'FIXED_PER_FLAT', '1500.00');
  await page.getByLabel('Description (optional)').fill('As decided in the SGM of 12-Dec-2026');
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await expect(page.getByTestId('charge-preview-summary')).toContainText('4 flats · total ₹6,000.00');
  await expect(page.getByRole('row', { name: /BL-G01/ })).toContainText('Owner not recorded');
  await check(page, 'S43-preview-en');
  expect(count('SELECT count(*) FROM one_time_charge')).toBe(0);
  await page.getByRole('button', { name: 'Back', exact: true }).click();
  await expect(page.getByLabel('Title', { exact: true })).toHaveValue(TITLE);

  // issue, details, "Show bills" (AC-2.1, 4.1, 4.2)
  await issue(page, 4);
  const chargeId = page.url().split('/').at(-1)!;
  await expect(page.getByTestId('charge-title')).toHaveText(TITLE);
  expect(count(`SELECT count(*) FROM bill WHERE one_time_charge_id = '${chargeId}' AND billing_month IS NULL`)).toBe(4);
  await inEveryLanguage(page, admin, `/billing/charges/${chargeId}`, 'charge-title', 'S44-charge');
  await page.getByRole('link', { name: 'Show bills' }).click();
  await expect(page.getByTestId('charge-chip')).toContainText(TITLE);
  await expect(page.getByTestId('list-count')).toContainText('4');
  await inEveryLanguage(page, admin, `/bills?chargeId=${chargeId}`, 'charge-chip', 'S24-bills-of-charge');
  await page.getByRole('button', { name: 'Show bills of all charges' }).click();
  await expect(page.getByTestId('list-count')).toContainText('8');
  await page.getByLabel('Kind').selectOption('MONTHLY');
  await expect(page.getByTestId('list-count')).toContainText('4');
  await expect(page.locator('main')).not.toContainText(TITLE);

  // a payment settles the monthly bill and the one-time bill of BL-101; the receipt names both (AC-3.3, 3.8)
  await recordPayment(page, 'BL-101', '2500.00', 'E2EF006A', 'Asha Rao');
  await expect(page.getByTestId('receipt-allocations')).toContainText(TITLE);
  await expect(page.getByTestId('receipt-allocations')).toContainText('₹1,000.00');
  await check(page, 'S31-payment-en');

  // S-25 as the committee sees it, and one bill cancelled (AC-4.4, 5.1)
  const billOf = (flat: string) =>
    sql(
      `SELECT b.id FROM bill b JOIN flat f ON f.id = b.flat_id WHERE f.number = '${flat}' AND b.one_time_charge_id = '${chargeId}'`,
    );
  await inEveryLanguage(page, admin, `/bills/${billOf('102')}`, 'bill-title', 'S25-bill');
  await page.goto(`/bills/${billOf('G01')}`);
  await page.getByRole('button', { name: 'Cancel bill' }).click();
  const one = page.getByRole('alertdialog');
  await expect(one).toContainText('issue a new one-time charge');
  await one.getByLabel(/Reason/).fill('Not for the shop');
  await one.getByRole('button', { name: 'Cancel the bill' }).click();
  await expect(page.locator('main')).toContainText('Not for the shop');

  // the whole charge is refused because BL-101 is paid, and the bill is named; nothing changed (AC-5.4)
  await page.goto(`/billing/charges/${chargeId}`);
  await expect(page.getByTestId('charge-status')).toHaveText('Partly cancelled');
  await page.getByRole('button', { name: 'Cancel whole charge' }).click();
  const whole = page.getByRole('alertdialog');
  await whole.getByLabel(/Reason/).fill('Wrong amount');
  await whole.getByLabel('Type the number of live bills').fill('3');
  await whole.getByRole('button', { name: 'Cancel all its bills' }).click();
  await expect(whole).toContainText(/Bill \S+ has a payment and cannot be cancelled/);
  await check(page, 'S44-cancel-refused-en');
  await page.keyboard.press('Escape');
  expect(count(`SELECT count(*) FROM bill WHERE one_time_charge_id = '${chargeId}' AND status = 'CANCELLED'`)).toBe(1);

  // a second charge per sq.ft for two chosen flats, then cancelled as a whole (AC-1.4, 1.5, 5.3)
  await fillCharge(page, SECOND, 'OTHER', 'PER_SQFT', '20.00');
  await page.getByLabel('Applies to').selectOption('SELECTED_FLATS');
  await page.getByRole('button', { name: 'Choose flats' }).click();
  await page.getByLabel('Choose BL-102').click();
  await page.getByLabel('Choose BL-103').click();
  await check(page, 'S43-flats-en');
  await issue(page, 2);
  await expect(page.getByTestId('charge-total')).toHaveText('₹32,000.00');
  await page.getByRole('button', { name: 'Cancel whole charge' }).click();
  await whole.getByLabel(/Reason/).fill('Work postponed');
  await whole.getByLabel('Type the number of live bills').fill('2');
  await whole.getByRole('button', { name: 'Cancel all its bills' }).click();
  await expect(page.getByText('This whole charge was cancelled')).toBeVisible();
  await expect(page.getByTestId('charge-outstanding')).toHaveText('₹0.00');
  await inEveryLanguage(page, admin, page.url(), 'charge-title', 'S44-cancelled');
  for (const lang of LANGUAGES) {
    await setLanguage(page, admin, lang);
    await page.goto('/billing/charges');
    await expect(page.locator('main')).toContainText(TITLE);
    await check(page, `S42-list-${lang}`);
  }

  // the notification log names the new type in every language and filters by it, without a change to that screen (AC-7.8)
  for (const [lang, label] of [
    ['hi', 'नया शुल्क'],
    ['mr', 'नवे शुल्क'],
    ['en', 'New charge'],
  ] as const) {
    await setLanguage(page, admin, lang);
    await page.goto('/notification-log');
    await page.locator('#log-category').selectOption('BILLS_PAYMENTS');
    await page.locator('#log-type').selectOption({ label });
    await expect(page.getByRole('row').filter({ hasText: 'Asha Rao' }).first()).toContainText(label);
    await check(page, `S39-log-${lang}`);
  }

  // the owner: the message opens the bill; My bills and My dues show the title (AC-6.1, 6.3, 6.4, 7.1, 7.2)
  const owner = await logIn(browser, request, OWNER);
  // the newest message is first, so the one of the first charge is the last of BL-102
  const message = owner.getByRole('link', { name: 'Open notification: New charge for BL-102' }).last();
  await expect(async () => {
    await owner.goto('/notifications');
    await expect(message).toBeVisible();
  }).toPass({ timeout: 30_000 });
  await message.click();
  await expect(owner.getByTestId('inbox-item-body')).toContainText(TITLE);
  await expect(owner.getByTestId('inbox-item-body')).toContainText('₹1,500.00');
  await owner.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(owner).toHaveURL(new RegExp(`/my-bills/${billOf('102')}$`));
  await expect(owner.getByTestId('bill-title')).toHaveText(TITLE);
  await inEveryLanguage(owner, OWNER.mobile, owner.url(), 'bill-title', 'S25-my-bill');
  for (const [url, name] of [
    ['/my-bills', 'S26-my-bills'],
    ['/my-dues', 'S33-my-dues'],
  ]) {
    for (const lang of LANGUAGES) {
      await setLanguage(owner, OWNER.mobile, lang);
      await owner.goto(url!);
      await expect(owner.locator('main')).toContainText(TITLE);
      await check(owner, `${name}-${lang}`);
    }
  }
  await owner.context().close();

  // the tenant (moved in on the 1st of this month) sees the bill of BL-102 only; the family member has no bills (AC-6.2, 6.5)
  const tenant = await logIn(browser, request, TENANT);
  await tenant.goto('/my-bills');
  await expect(tenant.locator('main')).toContainText(TITLE);
  await tenant.goto(`/my-bills/${billOf('102')}`);
  await expect(tenant.getByTestId('bill-title')).toHaveText(TITLE);
  await tenant.goto(`/my-bills/${billOf('103')}`);
  await expect(tenant.getByText('This bill does not exist.')).toBeVisible();
  await tenant.goto('/billing/charges');
  await expect(tenant.getByTestId('forbidden')).toBeVisible();
  await tenant.context().close();
  const family = await logIn(browser, request, FAMILY);
  await family.goto('/my-bills');
  await expect(family.getByTestId('forbidden')).toBeVisible();
  await family.context().close();
});
