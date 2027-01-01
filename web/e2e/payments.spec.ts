import type { Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { billNumber, recordPayment, setUpBillingAndGenerate } from './billing-world';
import { sql } from './db';
import {
  ADMIN,
  cutWords,
  expect,
  fitsTheWidth,
  tablesCutOff,
  logInAsAdmin,
  SCREENSHOTS_F004,
  setLanguage,
  shot,
  test,
  text,
} from './support';

/**
 * F-005 slice A to C, committee side: late-fee settings, dues, the account of a flat, a part payment with its receipt and PDF, the
 * reminder text, reversing the payment and the bill PDF. Starts from empty billing and an empty structure (wing BL from
 * seed-billing.sql) and leaves both empty again. The resident side is in my-dues.spec.ts.
 */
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
test.describe.configure({ mode: 'serial' });
test.beforeAll(() => {
  reset();
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-billing.sql'), 'utf8'));
});
test.afterAll(reset);

/** B-087 (AC-B087.2): in the narrow bill list no word of "Payment" is cut in two: one line for each word, in all three languages. */
async function wordsOfThePaymentColumn(page: Page) {
  // one bill is partly paid, one is unpaid and overdue: the longest texts of the column
  const move = (days: number) =>
    sql(`UPDATE bill SET bill_date = bill_date + ${days}, due_date = due_date + ${days} WHERE bill_number = '${billNumber(2)}';
         UPDATE flat_due SET due_date = due_date + ${days} WHERE flat_id = (SELECT flat_id FROM bill WHERE bill_number = '${billNumber(2)}')`);
  move(-40);
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, ADMIN.digits.slice(2), code);
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto('/bills');
    const cells = page.locator('[data-testid^="payment-status-"]').filter({ visible: true });
    await expect(cells).toHaveCount(4);
    await expect(cells.filter({ hasText: text(code, 'payments.billStatus.OVERDUE') })).toHaveCount(1);
    expect(await cutWords(cells), `words cut in two in ${code}`).toEqual([]);
    expect(await fitsTheWidth(page), `bills in ${code} at 390 px`).toBe(true);
    expect(await tablesCutOff(page), `bills in ${code} at 390 px`).toEqual([]);
    await shot(page, `S-24-bills-${code}`, SCREENSHOTS_F004);
    // B-043 (AC-B043.3): the status of an open due that is not late, in the same way
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto(`/dues/${sql(`SELECT flat_id FROM bill WHERE bill_number = '${billNumber(1)}'`)}`);
    const status = page.getByTestId('open-dues').locator('[data-stacked="status"]');
    await expect(status).toBeVisible();
    await expect(status).toHaveText([text(code, 'payments.billStatus.PARTLY_PAID')]);
    await expect(page.getByTestId('flat-payments').getByRole('link')).toBeVisible();
    expect(await tablesCutOff(page), `the account of a flat in ${code} at 390 px`).toEqual([]);
    expect(await cutWords(status), `the status of a due in ${code}`).toEqual([]);
  }
  move(40);
}

test('S-19, S-27 to S-31: late fee on, dues, a part payment, its receipt PDF, reminder, reverse', async ({
  page,
  request,
}) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);

  // S-19: the late-fee settings were saved
  await page.goto('/billing/settings');
  await expect(page.getByLabel('Late fee', { exact: true })).toHaveValue('SIMPLE_INTEREST');
  await expect(page.getByLabel('Interest rate (percent a year)')).toHaveValue('12.00');
  await shot(page, 'S-19-late-fee-settings', SCREENSHOTS_F004);

  // S-27: every flat owes 1,000.00
  await page.goto('/dues');
  await expect(page.getByTestId('dues-summary')).toContainText('Dues ₹4,000.00');
  await expect(page.getByRole('link', { name: 'Open the account of BL-101' })).toBeVisible();
  await shot(page, 'S-27-dues', SCREENSHOTS_F004);
  expect(await fitsTheWidth(page)).toBe(true);

  // S-28, S-29, S-31: a part payment of 400.00
  await recordPayment(page, 'BL-101', '400.00', 'E2EREF000001', 'Asha Rao');
  await expect(page.getByTestId('payment-amount')).toHaveText('₹400.00');
  await expect(page.getByTestId('receipt-allocations')).toContainText(billNumber(1));
  await shot(page, 'S-31-payment', SCREENSHOTS_F004);

  // AC-13.1: the receipt as PDF with a name made of the number only
  const [receipt] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download receipt' }).click(),
  ]);
  expect(receipt.suggestedFilename()).toMatch(/^Receipt-[A-Za-z0-9-]+\.pdf$/);
  const receiptPath = await receipt.path();
  expect(readFileSync(receiptPath).subarray(0, 5).toString('latin1')).toBe('%PDF-');

  // the account now shows 600.00 to pay, and the reminder text is only text to copy
  await page.getByRole('link', { name: 'Back to the account' }).click();
  await expect(page.getByText('₹600.00').first()).toBeVisible();
  await page.getByRole('button', { name: 'Reminder text' }).click();
  await expect(page.getByRole('alertdialog')).toContainText('Reminder from Green Meadows Society');
  await expect(page.getByRole('alertdialog')).toContainText('HSP does not send this message');
  await shot(page, 'S-28-reminder', SCREENSHOTS_F004);
  await page.keyboard.press('Escape');

  // S-30: the payments list
  await page.goto('/payments');
  await expect(page.getByRole('link', { name: /Open receipt/ })).toHaveCount(1);
  await shot(page, 'S-30-payments', SCREENSHOTS_F004);

  await wordsOfThePaymentColumn(page);

  // AC-5.x: reverse it; the dues are open again
  await page.goto('/payments');
  await page.getByRole('link', { name: /Open receipt/ }).click();
  await page.getByRole('button', { name: 'Reverse this payment' }).click();
  const dialog = page.getByRole('alertdialog');
  await dialog.getByLabel(/Reason/).fill('Cheque bounced at the bank');
  await shot(page, 'S-31-reverse-dialog', SCREENSHOTS_F004);
  await dialog.getByRole('button', { name: 'Reverse payment' }).click();
  await expect(page.getByTestId('payment-status')).toHaveText(/Reversed/);
  await shot(page, 'S-31-reversed', SCREENSHOTS_F004);
  await page.goto('/dues');
  await expect(page.getByTestId('dues-summary')).toContainText('Dues ₹4,000.00');

  // AC-14.1: the bill as PDF
  await page.goto('/bills');
  await page.getByRole('link', { name: `Open bill ${billNumber(1)}` }).click();
  const [bill] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download PDF' }).click(),
  ]);
  expect(bill.suggestedFilename()).toMatch(/^Bill-[A-Za-z0-9-]+\.pdf$/);
  expect(
    readFileSync(await bill.path())
      .subarray(0, 5)
      .toString('latin1'),
  ).toBe('%PDF-');
});

test('S-32: the opening balances page shows the flats', async ({ page, request }) => {
  test.setTimeout(120_000);
  await logInAsAdmin(page, request);
  await page.goto('/billing/opening-balances');
  await expect(page.getByRole('heading', { name: 'Opening balances' })).toBeVisible();
  await expect(page.getByText('BL-101').first()).toBeVisible();
  await shot(page, 'S-32-opening-balances', SCREENSHOTS_F004);
  expect(await fitsTheWidth(page)).toBe(true);
});
