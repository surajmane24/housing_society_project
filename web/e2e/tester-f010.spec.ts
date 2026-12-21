import path from 'node:path';
import { clearLoginLimits, sql } from './db';
import { expect, fitsTheWidth, logInAsAdmin, logInWithCode, RESIDENT, shot, test } from './support';

/**
 * QA (tester) F-010, slice A: the web inbox (S-34), the bell and the item page at 1280 and 390 px in English, Hindi and Marathi
 * (AC-4.1 to 4.5, 4.9, AC-18.1 own inbox only). The inbox rows are written with SQL (there is no real sender in slice A and no
 * feature requests a notification yet). Screenshots go to the QA folder of the feature. Starts and leaves the inbox empty.
 */
const QA = path.resolve(import.meta.dirname, '../../docs/features/F-010-notification-service/screenshots-qa');
const ADMIN_MOBILE = '+919000000101';
const cleanUp = () => sql(`DELETE FROM inbox_item WHERE created_by = 'qa-f010';`);
const resetRead = () =>
  sql(
    `UPDATE inbox_item SET read_at = CASE WHEN title ~ 'number [0-9]+$' AND substring(title from '[0-9]+$')::int % 3 = 0 THEN now() ELSE NULL END WHERE created_by = 'qa-f010' AND title <> 'Only for the resident'`,
  );

test.describe.configure({ mode: 'serial' });
test.beforeAll(() => {
  cleanUp();
  // 23 items for the first admin (two pages, one with a very long word), 1 for the resident
  sql(`
    INSERT INTO inbox_item (id, society_id, created_at, created_by, updated_at, updated_by, version, recipient_member_id, type, category,
                            title, body, read_at)
    SELECT gen_random_uuid(), m.society_id, now() - (g || ' minutes')::interval, 'qa-f010', now(), 'qa-f010', 0, m.id, 'TEST_NOTIFICATION', 'ACCOUNT',
           CASE WHEN g = 1 THEN 'Averyveryveryveryveryveryveryveryverylongwordwithoutanyspacesatall0123456789' ELSE 'Test message number ' || g END,
           'Body of the test message ' || g || E'\\nSecond line of the body.',
           NULL
    FROM society_member m JOIN person p ON p.id = m.person_id, generate_series(1, 23) g
    WHERE p.mobile = '${ADMIN_MOBILE}';
    INSERT INTO inbox_item (id, society_id, created_at, created_by, updated_at, updated_by, version, recipient_member_id, type, category, title, body)
    SELECT gen_random_uuid(), m.society_id, now(), 'qa-f010', now(), 'qa-f010', 0, m.id, 'TEST_NOTIFICATION', 'ACCOUNT', 'Only for the resident', 'Private to Ravi'
    FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+919000000102';
  `);
});
test.afterAll(() => {
  cleanUp();
  sql(`UPDATE person SET language = 'en' WHERE mobile = '${ADMIN_MOBILE}'`);
});

for (const [code, name, title, markAll] of [
  ['en', 'English', 'Notifications', 'Mark all as read'],
  ['hi', 'हिन्दी', 'सूचनाएँ', 'सभी को पढ़ा हुआ करें'],
  ['mr', 'मराठी', 'सूचना', 'सर्व वाचल्या म्हणून खूण करा'],
] as const) {
  test(`AC-4.1, 4.2: the bell, the inbox and an item in ${name} at 1280 and 390 px`, async ({ page, request }) => {
    sql(`UPDATE person SET language = '${code}' WHERE mobile = '${ADMIN_MOBILE}'`);
    resetRead();
    await logInAsAdmin(page, request);
    await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
    await page.goto('/notifications');
    await expect(page.getByRole('heading', { name: title, exact: true })).toBeVisible();
    // 23 items, 7 of them read (every third): 16 unread
    await expect(page.getByTestId('unread-count')).toHaveText('16');
    const text = await page.locator('body').innerText();
    expect(text, 'no raw translation key on screen').not.toMatch(
      /\b(notifications|notificationCategory|menu|common)\.[a-zA-Z.]+\b/,
    );
    expect(await fitsTheWidth(page)).toBe(true);
    await expect(page.getByRole('button', { name: markAll })).toBeVisible();
    await shot(page, `S-34-inbox-${code}`, QA);
    await page.setViewportSize({ width: 390, height: 844 });
    expect(await fitsTheWidth(page), 'inbox fits 390 px').toBe(true);
    await expect(page.getByTestId('notification-bell')).toBeVisible();
    await page.setViewportSize({ width: 1280, height: 800 });
    // an item opens and is marked read once
    await page.getByRole('link', { name: /Test message number 2$/ }).click();
    await page.waitForURL(/\/notifications\/[0-9a-f-]{36}$/);
    await expect(page.getByText('Second line of the body.')).toBeVisible();
    expect(await fitsTheWidth(page)).toBe(true);
    await shot(page, `S-34-item-${code}`, QA);
    await page.goto('/notifications');
    await expect(page.getByTestId('unread-count')).toHaveText('15');
  });
}

test('AC-4.4, 4.5, 4.9, 18.1: filters, mark all read, a resident sees only his own items', async ({
  page,
  request,
}) => {
  sql(`UPDATE person SET language = 'en' WHERE mobile = '${ADMIN_MOBILE}'`);
  resetRead();
  await logInAsAdmin(page, request);
  await page.goto('/notifications');
  await page.getByLabel('Unread only').selectOption('true');
  await expect(page.getByText('Unread', { exact: true }).first()).toBeVisible();
  await page.getByRole('button', { name: 'Mark all as read' }).click();
  await expect(page.getByTestId('unread-count')).toHaveCount(0);
  await expect(page.getByText('No notifications match the filters.')).toBeVisible();
  await shot(page, 'S-34-filter-nomatch', QA);
  expect(
    sql(
      `SELECT count(*) FROM inbox_item WHERE created_by = 'qa-f010' AND read_at IS NULL AND title <> 'Only for the resident'`,
    ),
  ).toBe('0');
  expect(
    sql(`SELECT count(*) FROM inbox_item WHERE title = 'Only for the resident' AND read_at IS NULL`),
    'the resident item is untouched',
  ).toBe('1');
  // the resident sees only his item; the admin's item by its id is not found and stays as it is
  sql(`UPDATE inbox_item SET read_at = NULL WHERE created_by = 'qa-f010' AND title = 'Test message number 2'`);
  const adminItem = sql(`SELECT id FROM inbox_item WHERE created_by = 'qa-f010' AND title = 'Test message number 2'`);
  clearLoginLimits();
  await page.context().clearCookies();
  await page.goto('/login');
  await page.evaluate(() => window.localStorage.clear());
  await page.reload();
  await logInWithCode(page, request, RESIDENT);
  await page.goto('/notifications');
  await expect(page.getByText('Only for the resident')).toBeVisible();
  await expect(page.getByText('Test message number')).toHaveCount(0);
  await expect(page.getByTestId('unread-count')).toHaveText('1');
  await shot(page, 'S-34-resident', QA);
  await page.goto(`/notifications/${adminItem}`);
  await expect(page.getByText('This notification was not found.')).toBeVisible();
  expect(
    sql(`SELECT count(*) FROM inbox_item WHERE id = '${adminItem}' AND read_at IS NULL`),
    'not marked read by another person',
  ).toBe('1');
});
