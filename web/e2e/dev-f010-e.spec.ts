import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { Page } from '@playwright/test';
import { setUpBillingAndGenerate } from './billing-world';
import { sql } from './db';
import { expect, fitsTheWidth, logInAsAdmin, shot, test } from './support';

/**
 * Developer F-010 slice E: "Send reminder" on the flat account (S-40) and "Send reminders" on the dues list (S-41) in a real browser,
 * at 1280 and 390 px, in English, Hindi and Marathi. BL-102 has an owner and a tenant (seed-billing.sql). Sends for real once, then the
 * 24-hour rule shows. Starts and leaves billing and notifications empty.
 */
const DIR = process.env.E2E_SCREENSHOT_DIR ?? path.resolve(import.meta.dirname, '../e2e-screenshots');
const BL102 = 'b2000000-0000-4000-8000-000000000002';
const RAW_KEY = /\bsendReminder\.[a-zA-Z.]+\b/;
const reset = () =>
  sql(`
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM inbox_item; DELETE FROM notification_request; DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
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

async function setLanguage(page: Page, code: string) {
  sql(`UPDATE person SET language = '${code}' WHERE mobile = '+919000000101'`);
  await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
}

async function check(page: Page, name: string) {
  await expect(page.locator('body')).not.toContainText(RAW_KEY);
  await shot(page, name, DIR);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
    expect(await fitsTheWidth(page), `${name} fits ${width} px`).toBe(true);
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

test('S-40, S-41: send reminder to one flat and to the list, at 1280 and 390 px in en, hi and mr', async ({
  page,
  request,
}) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);

  // S-40 in English: the owner and the tenant, their channels, the English text and the note
  await page.goto(`/dues/${BL102}`);
  await page.getByRole('button', { name: 'Send reminder', exact: true }).click();
  const dialog = page.getByRole('alertdialog');
  const people = dialog.getByTestId('reminder-recipients');
  await expect(people).toContainText('Bela Joshi');
  await expect(people).toContainText('Owner');
  await expect(people).toContainText('Vikram Shah');
  await expect(people).toContainText('Tenant');
  await expect(dialog.getByTestId('reminder-text-en')).toContainText('BL-102');
  await expect(
    dialog.getByText('Each person gets it in their own language, with the amounts they can see'),
  ).toBeVisible();
  await expect(dialog.getByTestId('reminder-last')).toHaveText('Last reminder: none');
  await check(page, 'S-F010e-send-reminder-en');

  for (const lang of ['hi', 'mr']) {
    await setLanguage(page, lang);
    await page.reload();
    await page.getByRole('button', { name: lang === 'hi' ? /^रिमाइंडर भेजें$/ : /^आठवण पाठवा$/ }).click();
    await expect(page.getByRole('alertdialog').getByTestId('reminder-recipients')).toBeVisible();
    await check(page, `S-F010e-send-reminder-${lang}`);
  }

  // send it (English), then the 24-hour rule
  await setLanguage(page, 'en');
  await page.reload();
  await page.getByRole('button', { name: 'Send reminder', exact: true }).click();
  await expect(page.getByRole('alertdialog').getByTestId('reminder-recipients')).toBeVisible();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Send reminder', exact: true }).click();
  await expect(page.getByTestId('reminder-sent')).toHaveText('Reminder sent to 2 people');
  await check(page, 'S-F010e-send-reminder-sent-en');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel' }).click();
  await page.getByRole('button', { name: 'Send reminder', exact: true }).click();
  await expect(page.getByRole('alertdialog').getByRole('alert')).toContainText('you can send again after');
  await expect(
    page.getByRole('alertdialog').getByRole('button', { name: 'Send reminder', exact: true }),
  ).toBeDisabled();
  await check(page, 'S-F010e-send-reminder-24h-en');
  expect(
    Number(sql(`SELECT count(*) FROM notification_request WHERE type = 'DUES_REMINDER' AND flat_id = '${BL102}'`)),
  ).toBe(1);

  // S-41: the dues list, BL-102 skipped (reminded in the last 24 hours)
  for (const lang of ['en', 'hi', 'mr']) {
    await setLanguage(page, lang);
    await page.goto('/dues');
    await page
      .getByRole('button', {
        name: lang === 'en' ? /^Send reminders$/ : lang === 'hi' ? /^सभी को रिमाइंडर भेजें$/ : /^सर्वांना आठवण पाठवा$/,
      })
      .click();
    await expect(page.getByRole('alertdialog').getByTestId('bulk-reminder-counts')).toBeVisible();
    await check(page, `S-F010e-bulk-reminder-${lang}`);
    await page.getByRole('alertdialog').getByRole('button').first().click();
  }
  await setLanguage(page, 'en');
  await page.reload();
  await page.getByRole('button', { name: 'Send reminders', exact: true }).click();
  const bulk = page.getByRole('alertdialog');
  await expect(bulk.getByTestId('bulk-reminder-counts')).toContainText('Skipped, reminded in the last 24 hours: 1');
  await bulk.getByRole('button', { name: 'Send reminders', exact: true }).click();
  await expect(bulk.getByTestId('bulk-reminder-skipped')).toContainText('BL-102 — reminded in the last 24 hours');
  await check(page, 'S-F010e-bulk-reminder-result-en');
});
