import type { APIRequestContext, Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { billNumber, recordPayment, setUpBillingAndGenerate } from './billing-world';
import { clearLoginLimits, sql } from './db';
import {
  expect,
  fitsTheWidth,
  logInAsAdmin,
  logInWithCode,
  SCREENSHOTS_F004,
  shot,
  tablesCutOff,
  test,
} from './support';

/**
 * F-005 US-15, US-16: what an owner, a tenant, a new owner "since" a later date and a family member see of dues and payments.
 * Starts from empty billing; wing BL (seed-billing.sql) and the new owner Nina (seed-payments.sql); leaves both empty again.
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
  for (const file of ['seed-billing.sql', 'seed-payments.sql'])
    sql(readFileSync(path.resolve(import.meta.dirname, file), 'utf8'));
});
test.afterAll(reset);

const OWNER = { mobile: '+91 90000 00702', digits: '919000000702' };
const TENANT = { mobile: '+91 90000 00703', digits: '919000000703' };
const FAMILY = { mobile: '+91 90000 00704', digits: '919000000704' };
const NINA = { mobile: '+91 90000 00705', digits: '919000000705' };

async function logInAs(page: Page, request: APIRequestContext, who: typeof OWNER) {
  // leave the page first: its own token renewal must not set the cookie again after it is cleared
  await page.goto('about:blank');
  await page.context().clearCookies();
  clearLoginLimits();
  await page.goto('/login');
  const form = page.getByLabel('Mobile number');
  const shown = await form.waitFor({ timeout: 20_000 }).then(
    () => true,
    () => false,
  );
  if (!shown)
    throw new Error(
      `no login form for ${who.digits} at ${page.url()}: ${(await page.locator('body').innerText()).slice(0, 300)}`,
    );
  await logInWithCode(page, request, who);
  await expect(page.getByTestId('greeting')).toBeVisible();
}

test('S-33: owner, tenant, new owner and family member', async ({ page, request }) => {
  test.setTimeout(480_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);

  // the bill of BL-101 is from before Nina became its owner (today): three days back (the database owner may, the API never does)
  sql(`UPDATE bill SET bill_date = bill_date - 3, due_date = due_date - 3 WHERE flat_id = 'b2000000-0000-4000-8000-000000000001';
       UPDATE flat_due SET due_date = due_date - 3 WHERE flat_id = 'b2000000-0000-4000-8000-000000000001'`);

  // Nina, owner of BL-101 since today, sees the open bill of the flat (it still has something to pay) and no payment
  await logInAs(page, request, NINA);
  await page.goto('/my-dues');
  await expect(page.getByTestId('my-dues-BL-101')).toBeVisible();
  await expect(page.getByTestId('my-total')).toHaveText('₹1,000.00');
  await page.goto('/my-bills');
  await expect(page.getByRole('link', { name: `Open bill ${billNumber(1)}` })).toBeVisible();

  // the committee records a part payment for BL-102 and the full amount for BL-101
  await page.goto('about:blank');
  await page.context().clearCookies();
  await logInAsAdmin(page, request);
  await recordPayment(page, 'BL-102', '300.00', 'E2EREF000002', 'Bela Joshi');
  await recordPayment(page, 'BL-101', '1000.00', 'E2EREF000003', 'Asha Rao');

  // that payment is from before her time too
  sql(`UPDATE flat_credit SET received_on = received_on - 3 WHERE payment_id IN (SELECT id FROM payment WHERE reference = 'E2EREF000003');
       UPDATE payment SET received_on = received_on - 3 WHERE reference = 'E2EREF000003'`);

  // the owner of BL-102 and BL-103: two cards, one payment, the receipt PDF from the own address
  await logInAs(page, request, OWNER);
  await page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'My dues' }).click();
  await expect(page.getByRole('heading', { name: 'My dues and payments' })).toBeVisible();
  await expect(page.getByTestId('my-dues-BL-102').getByTestId('my-total')).toHaveText('₹700.00');
  await expect(page.getByTestId('my-dues-BL-103').getByTestId('my-total')).toHaveText('₹1,000.00');
  await expect(page.getByTestId('my-dues-BL-101')).toHaveCount(0);
  await shot(page, 'S-33-my-dues-owner', SCREENSHOTS_F004);
  expect(await fitsTheWidth(page)).toBe(true);
  // B-129: on a phone no amount, date or status of the three lists stands outside its table
  await page.setViewportSize({ width: 390, height: 844 });
  expect(await tablesCutOff(page), 'my dues at 390 px').toEqual([]);
  await page.goto('/my-bills');
  await expect(page.getByRole('link', { name: /Open bill/ }).first()).toBeVisible();
  expect(await tablesCutOff(page), 'my bills at 390 px').toEqual([]);
  await page.goto('/my-dues');
  await expect(page.getByRole('link', { name: /Open receipt/ })).toBeVisible();
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.getByRole('link', { name: /Open receipt/ }).click();
  await expect(page.getByTestId('receipt-title')).toBeVisible();
  await expect(page.getByRole('button', { name: /Reverse/ })).toHaveCount(0);
  await shot(page, 'S-31-own-payment', SCREENSHOTS_F004);
  const [receipt] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download receipt' }).click(),
  ]);
  expect(
    readFileSync(await receipt.path())
      .subarray(0, 5)
      .toString('latin1'),
  ).toBe('%PDF-');
  const paymentOfBL101 = sql(`SELECT id FROM payment WHERE reference = 'E2EREF000003'`);
  await page.goto(`/my-payments/${paymentOfBL101}`);
  await expect(page.getByText('The payment could not be loaded.')).toBeVisible();

  // the tenant of BL-102 sees that flat only, with the payment received after the move-in
  await logInAs(page, request, TENANT);
  await page.goto('/my-dues');
  await expect(page.getByTestId('my-dues-BL-102').getByTestId('my-total')).toHaveText('₹700.00');
  await expect(page.getByTestId('my-advance')).toHaveCount(0);
  await expect(page.getByRole('link', { name: /Open receipt/ })).toHaveCount(1);

  // Nina: BL-101 is paid in full by a payment from before her time, so she sees no dues, no payment and no bill
  await logInAs(page, request, NINA);
  await page.goto('/my-dues');
  await expect(page.getByTestId('my-no-dues')).toBeVisible();
  await expect(page.getByText('No payment is shown yet.')).toBeVisible();
  await shot(page, 'S-33-my-dues-new-owner', SCREENSHOTS_F004);
  await page.goto('/my-bills');
  await expect(page.getByRole('link', { name: `Open bill ${billNumber(1)}` })).toHaveCount(0);

  // a family member has no My dues in the menu and no access to the page
  await logInAs(page, request, FAMILY);
  await expect(page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'My dues' })).toHaveCount(
    0,
  );
  await page.goto('/my-dues');
  await expect(page.getByTestId('forbidden')).toBeVisible();
});
