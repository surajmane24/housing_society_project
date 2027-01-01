import type { Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { recordPayment, setUpBillingAndGenerate } from './billing-world';
import { clearLoginLimits, sql } from './db';
import { expect, fitsTheWidth, logInAsAdmin, logInWithCode, shot, test } from './support';

/**
 * QA (tester) F-005: screens that the developer's specs did not photograph (S-24, S-25, S-26, S-28, S-29, in English and Hindi) and the
 * default of the payment form (AC-3.1). Screenshots go to the QA folder of the feature. Starts and leaves billing empty.
 */
const QA = path.resolve(import.meta.dirname, '../../docs/features/F-005-payments-dues/screenshots-qa');
const reset = () =>
  sql(`
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM inbox_item; DELETE FROM notification_request; DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM refresh_token; DELETE FROM login_session; DELETE FROM login_code;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile LIKE '+91900000070_');
    DELETE FROM known_device; DELETE FROM person WHERE mobile LIKE '+91900000070_';
  `);
const todayIst = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());

test.describe.configure({ mode: 'serial' });
test.beforeAll(() => {
  reset();
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-billing.sql'), 'utf8'));
});
test.afterAll(reset);

async function openRecordForm(page: Page, flat: string) {
  await page.goto('/dues');
  await page.getByLabel('Search', { exact: true }).fill(flat);
  await page.getByRole('link', { name: `Open the account of ${flat}` }).click();
  await page
    .getByRole('link', { name: 'Record payment' })
    .or(page.getByRole('button', { name: 'Record payment' }))
    .first()
    .click();
  await expect(page.getByLabel('Amount', { exact: true })).toBeVisible();
}

test('S-24, S-25, S-28, S-29 photographed; the form starts with today as the date received', async ({
  page,
  request,
}) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);
  await page.goto('/bills');
  await shot(page, 'S-24-bills', QA);
  expect(await fitsTheWidth(page)).toBe(true);
  await openRecordForm(page, 'BL-101');
  await expect(page.getByLabel('Received on')).toHaveValue(todayIst);
  await page.getByLabel('Amount', { exact: true }).fill('400.00');
  await expect(page.getByTestId('preview')).toContainText('₹');
  await shot(page, 'S-29-record-payment', QA);
  expect(await fitsTheWidth(page)).toBe(true);
  await recordPayment(page, 'BL-102', '1000.00', 'QAREF0000001', 'Bela Joshi');
  await page.goto('/bills');
  await page
    .getByRole('link', { name: /Open bill/ })
    .first()
    .click();
  await expect(page.getByText(/Paid|Unpaid|Partly paid/).first()).toBeVisible();
  await shot(page, 'S-25-bill-details', QA);
  await page.goto('/dues');
  await page.getByLabel('Search', { exact: true }).fill('BL-101');
  await page.getByRole('link', { name: 'Open the account of BL-101' }).click();
  await shot(page, 'S-28-flat-account', QA);
});

// AC-3.1: "Received from" starts with the primary owner's name (BL-101: Asha Rao) and the dues of the flat are on the form (BUG-1, fixed).
test('AC-3.1: the form proposes the primary owner as "Received from"', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await openRecordForm(page, 'BL-101');
  await expect(page.getByLabel('Received from')).toHaveValue('Asha Rao', { timeout: 3_000 });
  await expect(page.getByTestId('form-dues')).toBeVisible();
  // a flat without an owner starts empty
  await openRecordForm(page, 'BL-G01');
  await expect(page.getByLabel('Received from')).toHaveValue('');
});

// BUG-8 (round 2): the "Dues of this flat" card of the Record payment form holds every due, its "Still to pay" and the status inside the card at 390 px, with no sideways scroll in the card.
test('BUG-8: the dues card of the Record payment form fits at 390 px and the 1280 px table is unchanged', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await page.setViewportSize({ width: 390, height: 844 });
  await openRecordForm(page, 'BL-101');
  const card = page.getByTestId('form-dues').locator('xpath=..');
  await expect(page.getByTestId('open-dues')).toBeVisible();
  const cardBox = (await card.boundingBox())!;
  const rows = page.getByTestId('open-dues').locator('tbody tr');
  expect(await rows.count()).toBeGreaterThan(0);
  expect(await card.evaluate((el) => el.scrollWidth <= el.clientWidth), 'no inner horizontal overflow').toBe(true);
  expect(await page.getByTestId('open-dues').evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(true);
  for (let i = 0; i < (await rows.count()); i++) {
    const row = rows.nth(i);
    // the stacked second line holds the due date and "Still to pay" (a bill of this flat has an amount in rupees)
    const stacked = row.locator('[data-stacked="outstanding"]');
    await expect(stacked).toBeVisible();
    await expect(stacked).toContainText('₹');
    const box = (await stacked.boundingBox())!;
    expect(box.x).toBeGreaterThanOrEqual(cardBox.x);
    expect(box.x + box.width).toBeLessThanOrEqual(cardBox.x + cardBox.width);
    await expect(row.locator('[data-stacked="dueDate"]')).toBeVisible();
  }
  expect(await fitsTheWidth(page)).toBe(true);
  // 1280 px: the table keeps its four columns
  await page.setViewportSize({ width: 1280, height: 800 });
  await expect(page.getByTestId('open-dues').locator('thead th')).toHaveCount(4);
  await expect(page.getByTestId('open-dues').locator('thead th').nth(2)).toBeVisible();
});

test('S-29 in Hindi: no raw keys, fits the phone width', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  try {
    sql(`UPDATE person SET language = 'hi' WHERE mobile = '+919000000101'`);
    await page.goto('/dues/b2000000-0000-4000-8000-000000000001/pay');
    await expect(page.locator('form').first()).toBeVisible();
    const body = await page.locator('body').innerText();
    expect(body, 'no raw translation keys').not.toMatch(
      /\b(payments|dues|billing|menu|common|errors|validation)\.[a-zA-Z]+\b/,
    );
    await shot(page, 'S-29-record-payment-hi', QA);
    expect(await fitsTheWidth(page)).toBe(true);
  } finally {
    sql(`UPDATE person SET language = 'en' WHERE mobile = '+919000000101'`);
    await page.evaluate(() => window.localStorage.setItem('hsp.lang', 'en'));
  }
});

test('S-26: My bills of an owner, and the status on the bill page', async ({ page, request }) => {
  test.setTimeout(120_000);
  await page.goto('/login');
  await logInWithCode(page, request, { mobile: '9000000701', digits: '919000000701' });
  await page.goto('/my-bills');
  await expect(page.getByRole('link', { name: /Open bill/ })).toHaveCount(1);
  await shot(page, 'S-26-my-bills', QA);
  expect(await fitsTheWidth(page)).toBe(true);
  await page.getByRole('link', { name: /Open bill/ }).click();
  await expect(page.getByText(/Unpaid/).first()).toBeVisible();
  await shot(page, 'S-26-my-bill-details', QA);
});

// AC-7.1: a bill shown in My bills has its payment status and outstanding amount. (BUG-3, fixed).
test('AC-7.1: the My bills list shows the payment status', async ({ page, request }) => {
  test.setTimeout(120_000);
  clearLoginLimits(); // the code limit of one person is reached by the tests before this one in a full run
  await page.goto('/login');
  await logInWithCode(page, request, { mobile: '9000000701', digits: '919000000701' });
  await page.goto('/my-bills');
  await expect(
    page
      .getByRole('row')
      .filter({ hasText: 'BL-101' })
      .getByText(/Unpaid|Overdue/)
      .filter({ visible: true }),
  ).toBeVisible({ timeout: 3_000 });
});

// AC-9.1, 6.1, 9.4: what the committee screens must show (BUG-4 flat account payments, BUG-5 dues columns, BUG-6 reference column; all fixed).
test('AC-9.1: the dues list has the columns opening dues and bills outstanding', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await page.goto('/dues');
  await expect(page.getByRole('columnheader', { name: /Opening/i })).toBeVisible({ timeout: 3_000 });
  await expect(page.getByRole('columnheader', { name: /Bills/i })).toBeVisible({ timeout: 3_000 });
});

test('AC-6.1: the payments list has a reference column', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await page.goto('/payments');
  await expect(page.getByRole('columnheader', { name: /Reference/i })).toBeVisible({ timeout: 3_000 });
});

test('AC-9.4: the flat account lists the payments of the flat', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await page.goto('/dues/b2000000-0000-4000-8000-000000000002');
  await expect(page.getByRole('heading', { name: /Payments/i })).toBeVisible({ timeout: 3_000 });
});
