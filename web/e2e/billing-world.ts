import type { Page } from '@playwright/test';
import { expect } from './support';

/** The month in India, as the app counts it (the same as billing.spec.ts). */
const parts = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Kolkata',
  year: 'numeric',
  month: '2-digit',
}).formatToParts(new Date());
const YEAR = Number(parts.find((p) => p.type === 'year')!.value);
const MONTH_NO = Number(parts.find((p) => p.type === 'month')!.value);
export const MONTH = `${YEAR}-${String(MONTH_NO).padStart(2, '0')}`;
const FY_START = MONTH_NO >= 4 ? YEAR : YEAR - 1;
export const FY = `${FY_START}-${String((FY_START + 1) % 100).padStart(2, '0')}`;
export const billNumber = (n: number) => `${FY}/${String(n).padStart(6, '0')}`;

/**
 * Billing set up through the screens, the way a society does it: first month = this month, 15 days to pay, late fee 12 % a year, one
 * charge head of 1,000.00 for every flat, and the bills made (the four flats of seed-billing.sql: BL-101, BL-102, BL-103, BL-G01).
 * Needs a logged-in admin.
 */
export async function setUpBillingAndGenerate(page: Page) {
  await page.goto('/billing/settings');
  await page.getByLabel('First billing month').selectOption(MONTH);
  await page.getByLabel(/Days to pay/).fill('15');
  await page.getByLabel('Late fee', { exact: true }).selectOption('SIMPLE_INTEREST');
  await page.getByLabel('Interest rate (percent a year)').fill('12.00');
  await page.getByLabel('Grace days after the due date').fill('0');
  await page.getByRole('button', { name: 'Save settings' }).click();
  await expect(page.getByText('The billing settings are saved.')).toBeVisible();

  await page.goto('/billing/heads/new');
  await page.getByLabel('Name', { exact: true }).fill('Maintenance');
  await page.getByLabel('Method').selectOption('FIXED_PER_FLAT');
  await page.getByLabel('Residential rate (₹)').fill('1000.00');
  await page.getByLabel('Commercial rate (₹)').fill('1000.00');
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByTestId('head-name')).toHaveText('Maintenance');

  await page.goto('/billing/runs');
  await page.getByRole('button', { name: 'Preview' }).click();
  const panel = page.getByTestId('bill-preview');
  await expect(panel.getByRole('button', { name: 'Generate 4 bills' })).toBeEnabled();
  await panel.getByRole('button', { name: 'Generate 4 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Generate', exact: true }).click();
  await expect(page.getByText('4 bills were made.')).toBeVisible();
}

/** Records a UPI payment of `amount` for a flat from its account page (S-28, S-29) and leaves the page on the receipt details (S-31). */
export async function recordPayment(page: Page, flat: string, amount: string, reference: string, payer: string) {
  await page.goto('/dues');
  await page.getByLabel('Search', { exact: true }).fill(flat);
  await page.getByRole('link', { name: `Open the account of ${flat}` }).click();
  await page
    .getByRole('link', { name: 'Record payment' })
    .or(page.getByRole('button', { name: 'Record payment' }))
    .first()
    .click();
  await page.getByLabel('Amount', { exact: true }).fill(amount);
  await page.getByLabel('Mode').selectOption('UPI');
  await page.getByLabel(/Reference/).fill(reference);
  await page.getByLabel('Received from').fill(payer);
  await page.getByRole('button', { name: 'Record payment' }).click();
  await expect(page.getByText('Payment recorded')).toBeVisible();
  await page.getByRole('link', { name: 'Open receipt details' }).click();
  await expect(page.getByTestId('payment-status')).toBeVisible();
}
