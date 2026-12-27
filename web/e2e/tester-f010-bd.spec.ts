import path from 'node:path';
import { sql } from './db';
import type { APIRequestContext, Page } from '@playwright/test';
import { ADMIN, setAddress, expect, fitsTheWidth, logInAsAdmin, MAILPIT, shot, test } from './support';

/**
 * QA (tester) F-010, slices B, C, D (round 3): the screens that were only tested as components. Profile (e-mail confirmation,
 * notification settings, test message), billing settings (reminders and notifications), the notification log with its entry, and the
 * "last reminder" row of the flat account, at 1280 and 390 px in English, Hindi and Marathi. The e-mail confirmation and the test
 * message are done for real (code read from Mailpit). Starts and leaves the data as it found it.
 */
const QA = path.resolve(import.meta.dirname, '../../docs/features/F-010-notification-service/screenshots-qa');
const MOBILE = '+919000000101';
const ADDRESS = 'asha.qa.f010@example.com';
const FLAT_ID = 'f0100000-0000-4000-8000-000000000001';
const RAW_KEY =
  /\b(notifications|notificationCategory|notificationSettings|notificationLog|testMessage|emailConfirm|reminderSettings|menu|common|payments)\.[a-zA-Z.]+\b/;

test.describe.configure({ mode: 'serial' });

const cleanUp = () =>
  sql(`
    DELETE FROM notification_request WHERE created_by = 'qa-f010bd';
    DELETE FROM flat WHERE id = '${FLAT_ID}';
    DELETE FROM wing WHERE code = 'QF';
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.recipient_member_id IN (SELECT m.id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '${MOBILE}'));
    DELETE FROM notification WHERE recipient_member_id IN (SELECT m.id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '${MOBILE}');
    UPDATE person SET email = '${ADMIN.email}', email_confirmed_at = NULL, language = 'en' WHERE mobile = '${MOBILE}';
    DELETE FROM email_confirmation WHERE person_id IN (SELECT id FROM person WHERE mobile = '${MOBILE}');
    DELETE FROM notification_preference WHERE member_id IN (SELECT m.id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '${MOBILE}');
  `);

test.beforeAll(() => {
  cleanUp();
  sql(`
    INSERT INTO wing (id, society_id, created_at, created_by, updated_at, updated_by, version, code, name)
    SELECT 'f0100000-0000-4000-8000-0000000000a1', id, now(), 'qa-f010bd', now(), 'qa-f010bd', 0, 'QF', 'QA reminder wing'
    FROM society ORDER BY created_at LIMIT 1;
    INSERT INTO flat (id, society_id, created_at, created_by, updated_at, updated_by, version, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT '${FLAT_ID}', society_id, now(), 'qa-f010bd', now(), 'qa-f010bd', 0, id, 'Q-101', 1, 'TWO_BHK', 'RESIDENTIAL', 800.00, true
    FROM wing WHERE code = 'QF';
    INSERT INTO notification_request (id, society_id, created_at, created_by, updated_at, updated_by, type, request_key, priority, flat_id,
                                      recipient_rule, not_before, status, recipient_count, processed_at)
    SELECT gen_random_uuid(), society_id, now() - interval '2 hours', 'qa-f010bd', now(), 'qa-f010bd', 'DUES_REMINDER', 'qa-f010bd:1', 'NORMAL', '${FLAT_ID}',
           '{"kind":"PERSONS"}'::jsonb, now() - interval '2 hours', 'DONE', 3, now() - interval '2 hours'
    FROM flat WHERE id = '${FLAT_ID}';
  `);
});
test.afterAll(cleanUp);

async function setLanguage(page: Page, code: string) {
  sql(`UPDATE person SET language = '${code}' WHERE mobile = '${MOBILE}'`);
  await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
}

async function codeFromMailpit(request: APIRequestContext): Promise<string> {
  for (let i = 0; i < 40; i++) {
    const r = await request.get(`${MAILPIT}/api/v1/search`, { params: { query: `to:${ADDRESS}` } });
    const messages = ((await r.json()) as { messages?: { Snippet: string }[] }).messages ?? [];
    const code = messages.map((m) => m.Snippet.match(/\b(\d{6})\b/)?.[1]).find(Boolean);
    if (code) return code;
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw new Error('No confirmation code arrived in Mailpit');
}

test('AC-6.1 to 6.3, 9.1 to 9.4, 12.1, 12.2, 13.1, 13.4: confirm the e-mail, switch push off, send a test message, read it in the log', async ({
  page,
  request,
}) => {
  await logInAsAdmin(page, request);
  setAddress(MOBILE, ADDRESS); // a login confirms the address (F-025 AC-5.2); this new one is not confirmed
  await setLanguage(page, 'en');
  await page.goto('/profile');
  // AC-6.1: not confirmed, with "Send code"
  const confirm = page.getByTestId('email-confirm');
  await expect(confirm.getByTestId('email-confirm-status')).toHaveText('Not confirmed');
  await shot(page, 'S-F010bd-profile-unconfirmed-en', QA);
  await confirm.getByRole('button', { name: 'Send code' }).click();
  await expect(confirm.getByText('We sent a 6-digit code')).toBeVisible();
  // a wrong code first (AC-6.3), then the right one
  await confirm.getByLabel('6-digit code').fill('000000');
  await confirm.getByRole('button', { name: 'Confirm' }).click();
  await expect(confirm.getByRole('alert')).toBeVisible();
  const code = await codeFromMailpit(request);
  await confirm.getByLabel('6-digit code').fill(code);
  await confirm.getByRole('button', { name: 'Confirm' }).click();
  await expect(confirm.getByTestId('email-confirm-status')).toHaveText('Confirmed');
  // AC-9.1 to 9.3: In-app always on, the Account category locked
  const switches = page.getByTestId('notification-switches');
  await expect(switches).toBeVisible();
  await expect(switches.getByText('Always on').first()).toBeVisible();
  await expect(switches.getByText('Needed for your account').first()).toBeVisible();
  // AC-9.2: one push switch off (the first one that is not locked) and it stays off after a reload
  const free = switches.locator('[role="switch"]:not([disabled])').first();
  await expect(free).toBeChecked();
  await free.click();
  await expect(free).not.toBeChecked();
  await page.reload();
  await expect(
    page.getByTestId('notification-switches').locator('[role="switch"]:not([disabled])').first(),
  ).not.toBeChecked();
  // AC-12.1, 12.2: the test message, per Channel
  await page.getByRole('button', { name: 'Send me a test message' }).click();
  const results = page.getByTestId('test-message-results');
  await expect(results).toBeVisible();
  await expect(results.getByText('Inbox')).toBeVisible();
  await expect(results.getByText('Push')).toBeVisible();
  await expect(results.getByText('E-mail')).toBeVisible();
  await shot(page, 'S-F010bd-profile-confirmed-testmessage-en', QA);
  // the inbox has it (AC-12.1)
  await page.goto('/notifications');
  await expect(page.getByRole('link', { name: /Test message/ }).first()).toBeVisible();
  // AC-13.1, 13.4: the log shows it, the entry shows the masked address and no full address
  await page.goto('/notification-log');
  await expect(page.getByRole('heading', { name: 'Notification log', exact: true })).toBeVisible();
  await page
    .getByRole('link', { name: /Open log entry: .*Asha Patil/ })
    .first()
    .click();
  await page.waitForURL(/\/notification-log\/[0-9a-f-]{36}$/);
  await expect(page.getByText('a***@example.com').first()).toBeVisible();
  const text = await page.locator('body').innerText();
  expect(text).not.toContain(ADDRESS);
  expect(text).not.toMatch(/\b\d{6}\b.*code/i);
  await shot(page, 'S-F010bd-log-entry-en', QA);
  setAddress(MOBILE);
});

for (const [code, name] of [
  ['en', 'English'],
  ['hi', 'हिन्दी'],
  ['mr', 'मराठी'],
] as const) {
  test(`AC-6.1, 9.1, 11.1, 11.4, 13.1, 13.6: profile, billing settings, log and flat account in ${name} at 1280 and 390 px`, async ({
    page,
    request,
  }) => {
    await logInAsAdmin(page, request);
    await setLanguage(page, code);
    const pages: [string, string, string][] = [
      ['/profile', 'profile', 'email-confirm'],
      ['/billing/settings', 'billing-settings', ''],
      ['/notification-log', 'log', ''],
      [`/dues/${FLAT_ID}`, 'flat-account', ''],
    ];
    for (const [url, label, testId] of pages) {
      await page.goto(url);
      await page.waitForLoadState('networkidle');
      if (testId) await expect(page.getByTestId(testId)).toBeVisible();
      const text = await page.locator('body').innerText();
      expect(text, `${label} ${code}: no raw translation key`).not.toMatch(RAW_KEY);
      for (const width of [1280, 390]) {
        await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
        expect(await fitsTheWidth(page), `${label} ${code} fits ${width} px`).toBe(true);
      }
      await page.setViewportSize({ width: 1280, height: 800 });
      await shot(page, `S-F010bd-${label}-${code}`, QA);
    }
    // AC-13.6: the last reminder row of the flat account
    await page.goto(`/dues/${FLAT_ID}`);
    await expect(page.getByText(/\b3\b/).first()).toBeVisible();
    if (code === 'en') await expect(page.getByText(/Last reminder/)).toBeVisible();
    // the notification log lists the test message of the first test
    await page.goto('/notification-log');
    await expect(page.getByRole('link', { name: /Asha Patil/ }).first()).toBeVisible();
  });
}
