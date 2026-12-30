import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { Page } from '@playwright/test';
import { setUpBillingAndGenerate } from './billing-world';
import { sql } from './db';
import { API, expect, logIn, logInAsAdmin, test } from './support';

/**
 * QA (tester), F-006: the form of a one-time charge when something goes wrong between "Issue" and the answer (AC-2.3, 2.4, 2.5), against the real
 * server: billing is busy, the answer is lost after the charge was saved, the server breaks. Exactly one charge must exist in the end.
 */
const ISSUE = `${API}/api/v1/one-time-charges`;
const reset = () =>
  sql(`
    DROP TRIGGER IF EXISTS qa_f006_boom ON one_time_charge; DROP FUNCTION IF EXISTS qa_f006_boom();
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

const count = (statement: string) => Number(sql(statement));
const charges = () => count('SELECT count(*) FROM one_time_charge');
const bills = () => count("SELECT count(*) FROM bill WHERE kind = 'ONE_TIME'");

async function previewed(page: Page, title: string) {
  await page.goto('/billing/charges/new');
  await page.getByLabel('Title', { exact: true }).fill(title);
  await page.getByLabel('Category').selectOption('EVENT');
  await page.getByLabel(/^Amount per flat/).fill('250.00');
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await expect(page.getByTestId('charge-preview-summary')).toContainText('4 flats · total ₹1,000.00');
}

async function issue(page: Page) {
  await page.getByRole('button', { name: 'Issue 4 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Issue', exact: true }).click();
}

test('F-006 QA: busy, a lost answer and a broken server never give two charges, and the values stay', async ({
  page,
  request,
  browser,
}) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);
  const keys: string[] = [];
  page.on('request', (r) => {
    if (r.method() === 'POST' && r.url() === ISSUE) keys.push(r.headers()['idempotency-key'] ?? '');
  });

  // 1. "Billing is busy" (AC-2.5): the preview stays, the same key goes out again
  await previewed(page, 'Busy first');
  await page.route(
    ISSUE,
    (route) =>
      route.fulfill({
        status: 409,
        contentType: 'application/problem+json',
        headers: {
          'access-control-allow-origin': new URL(page.url()).origin,
          'access-control-allow-credentials': 'true',
        },
        body: JSON.stringify({ status: 409, code: 'BILLING_BUSY', title: 'busy' }),
      }),
    { times: 1 },
  );
  await issue(page);
  await expect(page.getByTestId('charge-failure')).toBeVisible();
  expect(charges()).toBe(0);
  await issue(page);
  await expect(page.getByTestId('charge-result')).toContainText('4 bills made');
  expect([charges(), bills()]).toEqual([1, 4]);
  expect(keys).toHaveLength(2);
  expect(keys[1]).toBe(keys[0]);

  // 2. the charge is saved but the answer is lost (AC-2.4): pressing "Issue" again shows the same charge
  keys.length = 0;
  await previewed(page, 'Lost answer');
  await page.route(
    ISSUE,
    async (route) => {
      await route.fetch();
      await route.abort('connectionreset');
    },
    { times: 1 },
  );
  await issue(page);
  await expect(page.getByTestId('charge-failure')).toBeVisible();
  expect([charges(), bills()]).toEqual([2, 8]);
  await issue(page);
  await expect(page.getByTestId('charge-result')).toContainText('4 bills made');
  expect([charges(), bills()]).toEqual([2, 8]);
  expect(new Set(keys).size).toBe(1);

  // 3. the answer is lost, then the user goes back and changes the amount: refused with a link to the charge that exists, no second one
  await previewed(page, 'Lost and changed');
  await page.route(
    ISSUE,
    async (route) => {
      await route.fetch();
      await route.abort('connectionreset');
    },
    { times: 1 },
  );
  await issue(page);
  await expect(page.getByTestId('charge-failure')).toBeVisible();
  await page.getByRole('button', { name: 'Back', exact: true }).click();
  await page.getByLabel(/^Amount per flat/).fill('250.50');
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await issue(page);
  await expect(page.getByTestId('charge-failure')).toContainText('This form was already used for another charge.');
  await expect(page.getByLabel('Title', { exact: true })).toHaveValue('Lost and changed');
  expect([charges(), bills()]).toEqual([3, 12]);
  await page.getByRole('link', { name: 'Open the charge' }).click();
  await expect(page.getByTestId('charge-title')).toHaveText('Lost and changed');
  await expect(page.getByTestId('charge-total')).toHaveText('₹1,000.00');

  // 4. an unexpected error in the database (a real 500): nothing is saved, no number is used, the same form works afterwards (AC-2.3)
  const last = () => count("SELECT max(last_number) FROM bill_sequence WHERE series = 'BILL'");
  const before = last();
  keys.length = 0;
  await previewed(page, 'Broken server');
  sql(`CREATE FUNCTION qa_f006_boom() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'boom for the test'; END $$;
       CREATE TRIGGER qa_f006_boom BEFORE INSERT ON one_time_charge FOR EACH ROW EXECUTE FUNCTION qa_f006_boom();`);
  const answer = page.waitForResponse((r) => r.url() === ISSUE && r.request().method() === 'POST');
  await issue(page);
  expect((await answer).status()).toBe(500);
  await expect(page.getByTestId('charge-failure')).toBeVisible();
  await expect(page.getByTestId('charge-failure')).not.toContainText(/boom|errors\./);
  expect([charges(), bills(), last()]).toEqual([3, 12, before]);
  sql('DROP TRIGGER qa_f006_boom ON one_time_charge; DROP FUNCTION qa_f006_boom();');
  await issue(page);
  await expect(page.getByTestId('charge-result')).toContainText('4 bills made');
  expect([charges(), bills(), last()]).toEqual([4, 16, before + 4]);
  expect(new Set(keys).size).toBe(1);

  // 5. "New one-time charge" after a result is a new form with a new key, empty again
  await page.getByRole('button', { name: 'New one-time charge' }).click();
  await expect(page.getByLabel('Title', { exact: true })).toHaveValue('');

  // the resident of BL-101 has one message per bill, not one per try (AC-7.5)
  const resident = await logIn(browser, request, { mobile: '9000000701', digits: '919000000701' });
  await expect(async () => {
    expect(
      count(
        "SELECT count(*) FROM inbox_item i JOIN society_member m ON m.id = i.recipient_member_id JOIN person p ON p.id = m.person_id WHERE p.mobile = '+919000000701' AND i.type = 'CHARGE_ISSUED'",
      ),
    ).toBe(4);
  }).toPass({ timeout: 30_000 });
  await resident.goto('/my-bills');
  for (const title of ['Busy first', 'Lost answer', 'Lost and changed', 'Broken server'])
    await expect(resident.getByRole('row').filter({ hasText: title })).toHaveCount(1);
  await resident.context().close();
});
