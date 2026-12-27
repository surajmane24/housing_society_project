import type { Page } from '@playwright/test';
import { sql } from './db';
import { emailOf, expect, logIn, logInAsAdmin, PDF, test } from './support';

/**
 * F-008, security tester: what a manager types also reaches the Inbox, the notification log and the reason of a withdrawal (the other screens are in
 * `notices-tester.spec.ts`), and a PDF with a script in it is only downloaded, never opened inside HSP. The watcher of `support.ts` fails the test on
 * any violation of the content security policy. Empties the notices of the test database before and after (never a real one, see `db.ts`).
 */
const ID = (n: number) => `f0086000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const SITA = { mobile: '9000000861', digits: '919000000861' };
const ASHA = '9000000101';
const TITLE = '</title><img src=x onerror=alert(1)><a href=javascript:alert(2)>pay</a>';
const REASON = '<iframe src=//example.test></iframe><svg onload=alert(3)>';
const AUDITED = "now(), 'e2e-f008s', now(), 'e2e-f008s', 0";
const COLUMNS = 'created_at, created_by, updated_at, updated_by, version';

const cleanUp = () =>
  sql(`
    DELETE FROM notice_read;
    DELETE FROM stored_file WHERE owner_type = 'NOTICE' OR purpose = 'NOTICE_FILE';
    DELETE FROM upload_attempt;
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.type LIKE 'NOTICE_%');
    DELETE FROM notification_request WHERE type LIKE 'NOTICE_%';
    DELETE FROM notice;
    DELETE FROM login_session WHERE member_id = '${ID(11)}';
    DELETE FROM login_code;
    DELETE FROM flat_link WHERE member_id = '${ID(11)}';
    DELETE FROM flat WHERE id = '${ID(30)}';
    DELETE FROM wing WHERE id = '${ID(29)}';
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id = '${ID(11)}';
    DELETE FROM known_device; DELETE FROM person WHERE id = '${ID(1)}';
  `);

test.beforeAll(() => {
  cleanUp();
  sql(`
    CREATE TEMP TABLE s AS SELECT m.society_id AS id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ASHA}' LIMIT 1;
    INSERT INTO wing (id, society_id, ${COLUMNS}, code, name) SELECT '${ID(29)}', id, ${AUDITED}, 'NS', 'Notice security' FROM s;
    INSERT INTO flat (id, society_id, ${COLUMNS}, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT '${ID(30)}', id, ${AUDITED}, '${ID(29)}', '301', 3, 'TWO_BHK', 'RESIDENTIAL', 850, true FROM s;
    INSERT INTO person (id, ${COLUMNS}, name, mobile, email, language) VALUES ('${ID(1)}', ${AUDITED}, 'Sita Joshi', '+91${SITA.mobile}', '${emailOf(SITA.digits)}', 'en');
    INSERT INTO society_member (id, society_id, ${COLUMNS}, person_id, roles, status, invited_at, invite_expires_at, activated_at)
    SELECT '${ID(11)}', id, ${AUDITED}, '${ID(1)}', ARRAY['OWNER']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM s;
    INSERT INTO flat_link (id, society_id, ${COLUMNS}, flat_id, member_id, relation, household, is_primary, moved_in_on)
    SELECT '${ID(21)}', id, ${AUDITED}, '${ID(30)}', '${ID(11)}', 'OWNER', 'OWNER', true, DATE '2024-01-01' FROM s;
  `);
});
test.afterAll(cleanUp);

/** The text stands in the page as it was typed, and nothing of it became an element. */
async function onlyText(page: Page, text: string) {
  await expect(page.locator('main')).toContainText(text);
  await expect(
    page.locator('main').locator('img[src="x"], iframe, embed, object, svg[onload], a[href^="javascript"]'),
  ).toHaveCount(0);
}

test('hostile text in the inbox, the notification log and a withdrawal; a PDF with a script is only downloaded', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(240_000);
  await logInAsAdmin(page, request);
  const sita = await logIn(browser, request, SITA);
  const dialogs: string[] = [];
  for (const p of [page, sita]) {
    p.on('dialog', (d) => {
      dialogs.push(d.message());
      void d.dismiss();
    });
  }

  await page.goto('/notices/new');
  await page.getByLabel('Title').fill(TITLE);
  await page.getByLabel('Category').selectOption('NEWS');
  await page.getByLabel('Text', { exact: true }).fill('Read the PDF');
  const script = Buffer.from('%PDF-1.4\n<script>alert(4)</script> /JavaScript (app.alert(5))\n');
  await page
    .getByLabel('Files (optional)')
    .setInputFiles({ name: '"><img src=x>.pdf', mimeType: 'text/html', buffer: Buffer.concat([script, PDF]) });
  await expect(page.getByRole('button', { name: 'Publish' })).toBeEnabled();
  await page.getByRole('button', { name: 'Publish' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Publish' }).click();
  await expect(page.getByTestId('notice-text')).toHaveText('Read the PDF');
  await onlyText(page, TITLE);
  const url = page.url();
  const id = url.split('/').pop()!;

  // the inbox of a resident: the list and the item
  const item = () => sql(`SELECT id FROM inbox_item WHERE source_id = '${id}' AND recipient_member_id = '${ID(11)}'`);
  await expect.poll(item, { timeout: 60_000 }).not.toBe('');
  await sita.goto('/notifications');
  await onlyText(sita, TITLE);
  await sita.goto(`/notifications/${item()}`);
  await onlyText(sita, TITLE);

  // the notice: the PDF is a download with a made name, no new page and nothing shown inside HSP
  await sita.goto(url);
  await onlyText(sita, TITLE);
  const [download] = await Promise.all([
    sita.waitForEvent('download'),
    sita.getByTestId('file-1').getByRole('button').click(),
  ]);
  expect(download.suggestedFilename()).toMatch(/^notice-\d{4}-\d{2}-\d{2}-1\.pdf$/);
  expect(sita.context().pages()).toHaveLength(1);

  // the notification log of the committee, and the reason of a withdrawal
  const entry = sql(`SELECT notification_id FROM inbox_item WHERE id = '${item()}'`);
  await page.goto(`/notification-log/${entry}`);
  await onlyText(page, TITLE);
  await page.goto(url);
  await page.getByRole('button', { name: 'Withdraw' }).click();
  await page.getByRole('alertdialog').getByRole('textbox').fill(REASON);
  await page.getByRole('alertdialog').getByRole('button', { name: 'Withdraw' }).click();
  await expect(page.getByTestId('notice-state')).toHaveText('Withdrawn');
  await onlyText(page, REASON);

  expect(dialogs).toEqual([]);
  await sita.context().close();
});
