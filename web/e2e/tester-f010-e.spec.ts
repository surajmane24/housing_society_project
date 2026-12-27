import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { APIRequestContext, Page } from '@playwright/test';
import { setUpBillingAndGenerate } from './billing-world';
import { clearLoginLimits, sql } from './db';
import { WEB, expect, fitsTheWidth, logInAsAdmin, logInWithCode, MAILPIT, setAddress, test } from './support';

/**
 * TESTER F-010 slice E (design 10.2 check 1 and 3, 10.5): in a real browser with the real Mailpit. BL-102 gets opening dues of
 * 1,500.00 next to this month's bill; owner Bela Joshi and tenant Vikram Shah (moved in on the 1st of this month) have confirmed
 * e-mail addresses. S-40 is opened in two tabs, confirmed with a double click in one: one reminder, two people; the other tab then
 * cannot send (24 h rule). Each person's e-mail (Mailpit), push Delivery and inbox carry his own "My dues" figures: the tenant never
 * the opening dues. S-40 / S-41 at 1280 and 390 px in en, hi and mr. Starts and leaves billing and notifications empty.
 */
const DIR = process.env.E2E_SCREENSHOT_DIR ?? path.resolve(import.meta.dirname, '../e2e-screenshots');
const BL102 = 'b2000000-0000-4000-8000-000000000002';
const RAW_KEY = /\b(sendReminder|notification|inbox)\.[a-zA-Z.]+\b/;
const BELA = 'bela.qa@example.com';
const VIKRAM = 'vikram.qa@example.com';
const reset = () =>
  sql(`
    DELETE FROM delivery_attempt; DELETE FROM delivery; DELETE FROM inbox_item; DELETE FROM notification; DELETE FROM notification_request;
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_line; DELETE FROM bill; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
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

async function setLanguage(page: Page, code: string) {
  sql(`UPDATE person SET language = '${code}' WHERE mobile = '+919000000101'`);
  await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
}

async function check(page: Page, name: string) {
  await expect(page.locator('body')).not.toContainText(RAW_KEY);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
    expect(await fitsTheWidth(page), `${name} fits ${width} px`).toBe(true);
    await page.screenshot({ path: path.join(DIR, `${name}-${width}.png`), fullPage: true });
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

interface Mail {
  ID: string;
  Subject: string;
  From: { Address: string; Name: string };
}

async function mailsTo(
  request: APIRequestContext,
  address: string,
): Promise<{ subject: string; text: string; from: string }[]> {
  for (let i = 0; i < 60; i++) {
    const r = await request.get(`${MAILPIT}/api/v1/search`, { params: { query: `to:${address}` } });
    const found = ((await r.json()) as { messages?: Mail[] }).messages ?? [];
    if (found.length > 0) {
      const out = [];
      for (const m of found) {
        const full = (await (await request.get(`${MAILPIT}/api/v1/message/${m.ID}`)).json()) as {
          Text: string;
          Subject: string;
        };
        out.push({ subject: full.Subject, text: full.Text, from: `${m.From.Name} <${m.From.Address}>` });
      }
      return out;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  return [];
}

const inr = (v: string) =>
  `₹${Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

test('S-40 / S-41 tester: own figures per person in e-mail, push and inbox; one reminder from two tabs and a double click', async ({
  page,
  request,
  context,
  browser,
}) => {
  test.setTimeout(400_000);
  await request.delete(`${MAILPIT}/api/v1/search`, { params: { query: `to:${BELA}` } });
  await request.delete(`${MAILPIT}/api/v1/search`, { params: { query: `to:${VIKRAM}` } });
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);

  // opening dues of 1,500.00 for BL-102 (due on the 1st of last month), confirmed e-mail for owner and tenant
  sql(`
    INSERT INTO opening_balance_setup (id, society_id, created_at, created_by, updated_at, updated_by, as_on)
      SELECT gen_random_uuid(), society_id, now(), 'qa', now(), 'qa', (date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata') - interval '1 month')::date
      FROM flat WHERE id = '${BL102}';
    INSERT INTO opening_balance (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, amount)
      SELECT 'e1000000-0000-4000-8000-000000000001', society_id, now(), 'qa', now(), 'qa', id, 'DUES', 1500.00 FROM flat WHERE id = '${BL102}';
    INSERT INTO flat_due (id, society_id, created_at, created_by, updated_at, updated_by, flat_id, kind, opening_balance_id, due_date, charges, outstanding)
      SELECT gen_random_uuid(), society_id, now(), 'qa', now(), 'qa', id, 'OPENING', 'e1000000-0000-4000-8000-000000000001',
             (date_trunc('month', now() AT TIME ZONE 'Asia/Kolkata') - interval '1 month')::date, 1500.00, 1500.00 FROM flat WHERE id = '${BL102}';
    UPDATE person SET email = '${BELA}', email_confirmed_at = now() WHERE mobile = '+919000000702';
    UPDATE person SET email = '${VIKRAM}', email_confirmed_at = now() WHERE mobile = '+919000000703';
  `);
  const bill = sql(`SELECT outstanding FROM flat_due WHERE flat_id = '${BL102}' AND kind = 'BILL'`);
  const tenantTotal = inr(bill);
  const ownerTotal = inr(String(Number(bill) + 1500));

  // S-40 in two tabs before anything is sent
  await page.goto(`/dues/${BL102}`);
  const other = await context.newPage();
  await other.goto(`/dues/${BL102}`);
  for (const p of [page, other]) {
    await p.getByRole('button', { name: 'Send reminder', exact: true }).click();
    await expect(p.getByRole('alertdialog').getByTestId('reminder-recipients')).toContainText('Vikram Shah');
  }
  const people = page.getByRole('alertdialog').getByTestId('reminder-recipients');
  // both have a confirmed address: e-mail with no reason in brackets
  await expect(people).not.toContainText('(no confirmed');
  await expect(page.getByRole('alertdialog').getByTestId('reminder-text-en')).toContainText(ownerTotal);
  await check(page, 'QA-F010e-S40-two-people-en');

  // a double click in the first tab
  await page.getByRole('alertdialog').getByRole('button', { name: 'Send reminder', exact: true }).dblclick();
  await expect(page.getByTestId('reminder-sent')).toHaveText('Reminder sent to 2 people');
  // the second tab presses too: refused, it shows the 24 h rule instead
  await other.getByRole('alertdialog').getByRole('button', { name: 'Send reminder', exact: true }).click();
  await expect(other.getByRole('alertdialog').getByRole('alert')).toContainText('you can send again after');
  await check(other, 'QA-F010e-S40-second-tab-24h-en');
  await other.close();
  expect(
    Number(sql(`SELECT count(*) FROM notification_request WHERE type = 'DUES_REMINDER' AND flat_id = '${BL102}'`)),
  ).toBe(1);
  expect(Number(sql(`SELECT count(*) FROM inbox_item WHERE type = 'DUES_REMINDER'`))).toBe(2);

  // the e-mails in Mailpit: each with his own figures, one-line subject and sender
  const [bela, ...moreBela] = await mailsTo(request, BELA);
  const [vikram, ...moreVikram] = await mailsTo(request, VIKRAM);
  if (!bela || !vikram) throw new Error('no reminder e-mail in Mailpit');
  expect(moreBela).toHaveLength(0);
  expect(moreVikram).toHaveLength(0);
  expect(bela.text).toContain(ownerTotal);
  expect(vikram.text).toContain(tenantTotal);
  expect(vikram.text).not.toContain('1,500.00');
  expect(vikram.text).not.toContain(ownerTotal);
  expect(vikram.text.toLowerCase()).not.toMatch(/opening|advance|other dues/);
  for (const m of [bela, vikram]) {
    expect(m.subject).not.toMatch(/[\r\n]/);
    expect(m.from).not.toMatch(/[\r\n]/);
  }
  // the push Deliveries (what the phone gets) and the inbox items
  const pushes = sql(
    `SELECT p.mobile || '|' || d.body FROM delivery d JOIN notification n ON n.id = d.notification_id JOIN society_member m ON m.id = d.recipient_member_id ` +
      `JOIN person p ON p.id = m.person_id WHERE n.type = 'DUES_REMINDER' AND d.channel = 'PUSH' ORDER BY p.mobile`,
  ).split('\n');
  expect(pushes).toHaveLength(2);
  expect(pushes[0]).toContain(ownerTotal);
  expect(pushes[1]).toContain(tenantTotal);
  expect(pushes[1]).not.toContain('1,500.00');

  // the tenant's own inbox in the browser at 390 px
  const tenantContext = await browser.newContext({ baseURL: WEB });
  const tenantPage = await tenantContext.newPage();
  clearLoginLimits();
  setAddress('9000000703'); // the login code goes to the registered address
  await tenantPage.goto('/login');
  await logInWithCode(tenantPage, request, { mobile: '9000000703', digits: '919000000703' });
  if (await tenantPage.getByRole('button', { name: 'Continue' }).isVisible())
    await tenantPage.getByRole('button', { name: 'Continue' }).click();
  await tenantPage.goto('/notifications');
  await expect(tenantPage.getByText(tenantTotal).first()).toBeVisible();
  await expect(tenantPage.locator('body')).not.toContainText('1,500.00');
  await check(tenantPage, 'QA-F010e-tenant-inbox-en');
  await tenantContext.close();

  // S-40 and S-41 in hi and mr at both widths (the dialog after the send shows the 24 h rule)
  for (const lang of ['hi', 'mr']) {
    await setLanguage(page, lang);
    await page.goto(`/dues/${BL102}`);
    await page.getByRole('button', { name: lang === 'hi' ? /^रिमाइंडर भेजें$/ : /^आठवण पाठवा$/ }).click();
    await expect(page.getByRole('alertdialog').getByTestId('reminder-recipients')).toBeVisible();
    await check(page, `QA-F010e-S40-24h-${lang}`);
    await page.goto('/dues');
    await page.getByRole('button', { name: lang === 'hi' ? /^सभी को रिमाइंडर भेजें$/ : /^सर्वांना आठवण पाठवा$/ }).click();
    await expect(page.getByRole('alertdialog').getByTestId('bulk-reminder-counts')).toBeVisible();
    await check(page, `QA-F010e-S41-${lang}`);
  }

  // S-41 in English: a double click on confirm reminds every other flat once, BL-102 is skipped
  await setLanguage(page, 'en');
  await page.goto('/dues');
  await page.getByRole('button', { name: 'Send reminders', exact: true }).click();
  const bulk = page.getByRole('alertdialog');
  await expect(bulk.getByTestId('bulk-reminder-counts')).toContainText('Skipped, reminded in the last 24 hours: 1');
  await check(page, 'QA-F010e-S41-preview-en');
  const bulkAudits = () =>
    Number(sql(`SELECT count(*) FROM audit_log WHERE action = 'DUES_REMINDER_SENT' AND detail->>'kind' = 'BULK'`));
  const auditsBefore = bulkAudits();
  await bulk.getByRole('button', { name: 'Send reminders', exact: true }).dblclick();
  await expect(bulk.getByTestId('bulk-reminder-skipped')).toContainText('BL-102');
  await check(page, 'QA-F010e-S41-result-en');
  expect(
    Number(
      sql(
        `SELECT count(*) FROM (SELECT flat_id FROM notification_request WHERE type = 'DUES_REMINDER' GROUP BY flat_id HAVING count(*) > 1) d`,
      ),
    ),
  ).toBe(0);
  expect(
    Number(sql(`SELECT count(*) FROM audit_log WHERE action = 'DUES_REMINDER_SENT' AND detail->>'kind' = 'BULK'`)),
  ).toBe(auditsBefore + 1);
});
