import type { Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { sql } from './db';
import { expect, fitsTheWidth, logInAsAdmin, logInWithCode, shot, SCREENSHOTS_F004, test } from './support';

/**
 * F-004: set-up, preview, generate, bills, print, cancel, and the resident's My bills, driven in the browser. Starts from an empty
 * billing set-up and an empty structure (wing BL with four flats from seed-billing.sql) and leaves both empty again.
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

// the month in India, as the app counts it
const parts = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Kolkata',
  year: 'numeric',
  month: '2-digit',
}).formatToParts(new Date());
const YEAR = Number(parts.find((p) => p.type === 'year')!.value);
const MONTH_NO = Number(parts.find((p) => p.type === 'month')!.value);
const MONTH = `${YEAR}-${String(MONTH_NO).padStart(2, '0')}`;
const LABEL = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(
  new Date(Date.UTC(YEAR, MONTH_NO - 1, 1)),
);
const FY_START = MONTH_NO >= 4 ? YEAR : YEAR - 1;
const FY = `${FY_START}-${String((FY_START + 1) % 100).padStart(2, '0')}`;
const number = (n: number) => `${FY}/${String(n).padStart(6, '0')}`;

const OWNER = { mobile: '+91 90000 00702', digits: '919000000702' };
const TENANT = { mobile: '+91 90000 00703', digits: '919000000703' };
const FAMILY = { mobile: '+91 90000 00704', digits: '919000000704' };

async function addHead(
  page: Page,
  o: { name: string; method: string; applies?: string; residential?: string; commercial?: string; unit?: string },
) {
  await page.goto('/billing/heads/new');
  await page.getByLabel('Name', { exact: true }).fill(o.name);
  await page.getByLabel('Method').selectOption(o.method);
  if (o.applies) await page.getByLabel('Applies to').selectOption(o.applies);
  if (o.residential) await page.getByLabel('Residential rate (₹)').fill(o.residential);
  if (o.commercial) await page.getByLabel('Commercial rate (₹)').fill(o.commercial);
  if (o.unit) await page.getByLabel('Rate per unit (₹)').fill(o.unit);
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByTestId('head-name')).toHaveText(o.name);
}

test('S-19 to S-25: set up billing, preview, generate, read and print a bill', async ({ page, request }) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await expect(
    page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'Billing' }),
  ).toBeVisible();

  // S-19: settings
  await page.goto('/billing/settings');
  await expect(page.getByLabel(/Bill day of the month/)).toHaveValue('1');
  await shot(page, 'S-19-settings-empty', SCREENSHOTS_F004);
  await page.getByLabel('First billing month').selectOption(MONTH);
  await page.getByLabel(/Days to pay/).fill('15');
  await page.getByLabel('Note on every bill').fill('Pay by the due date.\nThank you.');
  await page.getByRole('button', { name: 'Save settings' }).click();
  await expect(page.getByText('The billing settings are saved.')).toBeVisible();
  await shot(page, 'S-19-settings', SCREENSHOTS_F004);

  // S-20, S-21: charge heads
  await page.goto('/billing/heads');
  await expect(page.getByText('No charge heads yet. Add the first one.')).toBeVisible();
  await shot(page, 'S-20-heads-empty', SCREENSHOTS_F004);
  await addHead(page, { name: 'Maintenance', method: 'PER_SQFT', residential: '2.75', commercial: '5.00' });
  await shot(page, 'S-21-head', SCREENSHOTS_F004);
  await addHead(page, { name: 'Sinking fund', method: 'FIXED_PER_FLAT', residential: '500.00' });
  await addHead(page, {
    name: 'Non-occupancy charges',
    method: 'FIXED_PER_FLAT',
    applies: 'RENTED_FLATS',
    residential: '300.00',
  });
  await addHead(page, { name: 'Parking (four-wheeler)', method: 'PER_UNIT', unit: '500.00' });
  await page.getByRole('button', { name: 'Add flats' }).click();
  await page.getByLabel('Search flats').fill('101');
  await page.getByLabel('Choose BL-101').check();
  await page.getByRole('button', { name: 'Done' }).click();
  await page.getByLabel('Units for BL-101').fill('2');
  await page.getByRole('button', { name: 'Save flats' }).click();
  await expect(page.getByText('The selected flats are saved.')).toBeVisible();
  await shot(page, 'S-21-head-selected-flats', SCREENSHOTS_F004);
  await page.goto('/billing/heads');
  await expect(page.getByRole('link', { name: 'Open charge head Maintenance' })).toBeVisible();
  await expect(page.getByRole('cell', { name: 'Residential ₹2.75 · Commercial ₹5.00' })).toBeVisible();
  await shot(page, 'S-20-heads', SCREENSHOTS_F004);

  // S-22: preview
  await page.goto('/billing/runs');
  await expect(page.getByText('Automatic billing is off.')).toBeVisible();
  await page.getByRole('button', { name: 'Preview' }).click();
  const panel = page.getByTestId('bill-preview');
  await expect(panel).toContainText('4');
  await expect(panel.getByRole('row', { name: /BL-101.*₹3,837.50/ })).toBeVisible();
  await expect(panel.getByRole('button', { name: 'Generate 4 bills' })).toBeEnabled();
  await shot(page, 'S-22-preview', SCREENSHOTS_F004);

  // generate
  await panel.getByRole('button', { name: 'Generate 4 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Generate', exact: true }).click();
  await expect(page.getByText('4 bills were made.')).toBeVisible();
  await expect(page.getByRole('link', { name: `Open the run of ${LABEL}` })).toBeVisible();
  await shot(page, 'S-22-runs', SCREENSHOTS_F004);
  await page.getByRole('link', { name: `Open the run of ${LABEL}` }).click();
  await expect(page.getByRole('heading', { name: `Bill run of ${LABEL}` })).toBeVisible();
  await shot(page, 'S-23-run', SCREENSHOTS_F004);

  // S-24: the bills
  await page.goto('/bills');
  await expect(page.getByTestId('bills-summary')).toContainText('4 bills · live total ₹11,037.50');
  await expect(page.getByRole('link', { name: `Open bill ${number(1)}` })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(4)}` })).toBeVisible();
  await shot(page, 'S-24-bills', SCREENSHOTS_F004);
  expect(await fitsTheWidth(page)).toBe(true);

  // S-25: BL-101 (the first bill, in label order)
  await page.getByRole('link', { name: `Open bill ${number(1)}` }).click();
  await expect(page.getByTestId('bill-number')).toHaveText(number(1));
  await expect(page.getByTestId('bill-total')).toHaveText('₹3,837.50');
  await expect(page.getByText('850.00 sq.ft × ₹2.75')).toBeVisible();
  await expect(page.getByText('2 × ₹500.00')).toBeVisible();
  await expect(page.getByTestId('bill-note')).toContainText('Pay by the due date.');
  await expect(page.getByTestId('bill-note')).toContainText('Thank you.');
  await expect(page.getByTestId('bill-letterhead')).toContainText('Green Meadows Society');
  await shot(page, 'S-25-bill', SCREENSHOTS_F004);

  // AC-12.3: printing shows only the bill, on one A4 page
  await page.emulateMedia({ media: 'print' });
  await expect(page.getByRole('button', { name: 'Print' })).toBeHidden();
  await expect(page.getByRole('navigation')).toHaveCount(0);
  await expect(page.getByTestId('bill-total')).toBeVisible();
  const pdf = await page.pdf({ format: 'A4' });
  const pages = pdf.toString('latin1').match(/\/Type\s*\/Page(?![s\w])/g) ?? [];
  expect(pages).toHaveLength(1);
  await page.emulateMedia({ media: 'screen' });
  await expect(page.getByRole('button', { name: 'Print' })).toBeVisible();
});

test('S-26: My bills for the owner of two flats, the tenant and a family member (AC-13.1 to 13.6)', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000);
  // the owner of BL-102 and BL-103 sees both bills, with a flat filter, and not those of BL-101
  await page.goto('/login');
  await logInWithCode(page, request, OWNER);
  await expect(page.getByTestId('greeting')).toBeVisible();
  await page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'My bills' }).click();
  await expect(page.getByRole('heading', { name: 'My bills' })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(2)}` })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(3)}` })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(1)}` })).toHaveCount(0);
  await expect(page.getByLabel('Flat', { exact: true })).toBeVisible();
  await shot(page, 'S-26-my-bills', SCREENSHOTS_F004);
  const billOfBL101 = sql(`SELECT id FROM bill WHERE bill_number = '${number(1)}'`);
  await page.goto(`/my-bills/${billOfBL101}`);
  await expect(page.getByText('This bill does not exist.')).toBeVisible();
  await page.goto('/my-bills');
  await page.getByRole('link', { name: `Open bill ${number(2)}` }).click();
  await expect(page.getByTestId('bill-total')).toHaveText('₹3,275.00');
  await expect(page.getByRole('button', { name: 'Cancel bill' })).toHaveCount(0);

  // the tenant of BL-102 sees the bill of BL-102 (dated today, after the move-in) and not that of BL-103
  await page.context().clearCookies();
  await page.goto('/login');
  await logInWithCode(page, request, TENANT);
  await expect(page.getByTestId('greeting')).toBeVisible();
  await page.goto('/my-bills');
  await expect(page.getByRole('link', { name: `Open bill ${number(2)}` })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(3)}` })).toHaveCount(0);
  await expect(page.getByLabel('Flat', { exact: true })).toHaveCount(0);

  // a family member has no My bills in the menu and no access to the page
  await page.context().clearCookies();
  await page.goto('/login');
  await logInWithCode(page, request, FAMILY);
  await expect(page.getByTestId('greeting')).toBeVisible();
  await expect(page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'My bills' })).toHaveCount(
    0,
  );
  await page.goto('/my-bills');
  await expect(page.getByTestId('forbidden')).toBeVisible();
});

test('S-24, S-25: cancel a bill, bill again, cancel the month, the flat page link', async ({ page, request }) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);

  // cancel the bill of BL-G01 with a reason
  await page.goto(`/bills?month=${MONTH}`);
  await page.getByLabel('Search by flat or bill number').fill('G01');
  await expect(page.getByRole('link', { name: /Open bill/ })).toHaveCount(1);
  await page.getByRole('link', { name: `Open bill ${number(4)}` }).click();
  await page.getByRole('button', { name: 'Cancel bill' }).click();
  await page.getByLabel(/Reason/).fill('abc');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel the bill' }).click();
  await expect(page.getByText('This text is too long or too short')).toBeVisible();
  await page.getByLabel(/Reason/).fill('Wrong area used');
  await shot(page, 'S-25-cancel-dialog', SCREENSHOTS_F004);
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel the bill' }).click();
  await expect(page.getByText('This bill is cancelled')).toBeVisible();
  await expect(page.getByText(/Wrong area used/)).toBeVisible();
  await shot(page, 'S-25-bill-cancelled', SCREENSHOTS_F004);

  // generate again: one new bill with the next number
  await page.goto('/billing/runs');
  await page.getByRole('button', { name: 'Preview' }).click();
  await expect(page.getByTestId('bill-preview')).toContainText('Already billed');
  await page.getByRole('button', { name: 'Generate 1 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Generate', exact: true }).click();
  await expect(page.getByText('1 bills were made.')).toBeVisible();
  await page.goto(`/bills?month=${MONTH}`);
  await expect(page.getByRole('link', { name: `Open bill ${number(5)}` })).toBeVisible();
  await expect(page.getByTestId('bills-summary')).toContainText('5 bills · live total ₹11,037.50');

  // the flat page links to the bills of that flat
  await page.goto('/flats');
  await page.getByLabel('Search by flat, resident or number').fill('BL-101');
  await page.getByRole('link', { name: 'Open flat BL-101' }).click();
  await page.getByRole('link', { name: 'Bills', exact: true }).click();
  await expect(page).toHaveURL(/\/bills\?flatId=/);
  await expect(page.getByTestId('flat-chip')).toContainText('BL-101');
  await expect(page.getByRole('link', { name: `Open bill ${number(1)}` })).toBeVisible();
  await expect(page.getByRole('link', { name: `Open bill ${number(2)}` })).toHaveCount(0);

  // cancel every bill of the month: the month has to be typed
  await page.goto(`/bills?month=${MONTH}`);
  await page.getByRole('button', { name: `Cancel all bills of ${LABEL}` }).click();
  const dialog = page.getByRole('alertdialog');
  await dialog.getByLabel(/Reason/).fill('Billing again with new rates');
  await dialog.getByLabel('Type the month').fill('wrong month');
  await dialog.getByRole('button', { name: 'Cancel all bills' }).click();
  await expect(dialog.getByText('Type the month exactly as shown')).toBeVisible();
  await shot(page, 'S-24-cancel-month-dialog', SCREENSHOTS_F004);
  await dialog.getByLabel('Type the month').fill(LABEL.toLowerCase());
  await dialog.getByRole('button', { name: 'Cancel all bills' }).click();
  await expect(page.getByText(`4 bills of ${LABEL} were cancelled.`)).toBeVisible();
  await expect(page.getByTestId('bills-summary')).toContainText('live total ₹0.00');
  await shot(page, 'S-24-bills-cancelled', SCREENSHOTS_F004);
});
