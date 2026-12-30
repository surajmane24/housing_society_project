import type { Browser, Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { sql } from './db';
import {
  API,
  checkScreen,
  emailOf,
  expect,
  logIn,
  logInAsAdmin,
  PDF,
  picture,
  setLanguage,
  test,
  WEB,
} from './support';

/**
 * F-008 (S-50 to S-54) in the real browser: a Committee member writes a notice with a picture and a PDF and publishes it, an Owner reads and
 * downloads, the committee sees who read it, the notice is changed, a file is taken away, it is withdrawn, and every address the Owner kept
 * is refused. Every screen at 1280 and 390 px in English, Hindi and Marathi (AC-8.8). The watcher of `support.ts` fails the test on any content
 * security policy violation. Empties the notices of the test database before and after (never a real one, see `db.ts`).
 */
const ID = (n: number) => `f0080000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const KIRAN = { mobile: '9000000801', digits: '919000000801', name: 'Kiran Desai', n: 1 };
const NEHA = { mobile: '9000000802', digits: '919000000802', name: 'Neha Rane', n: 2 };
const OMAR = { mobile: '9000000803', digits: '919000000803', name: 'Omar Shaikh', n: 3 };
const ASHA = '9000000101';
const RAW = /\b(notices|noticeCategory|noticeState|files|menu|validation|errors|common|notifications)\.[a-zA-Z.]+\b/;
const TITLE = 'Water supply shut on Saturday';
const LONG_TITLE =
  'पाण्याची टाकी साफ करण्यासाठी शनिवारी सकाळी दहा ते दुपारी दोन वाजेपर्यंत सर्व इमारतींचा पाणीपुरवठा बंद राहील कृपया नोंद';
const TEXT = 'The tank will be cleaned.\n<b>Please</b> store water: https://example.test =1+1';
const MEMBERS = [1, 2, 3].map((n) => `'${ID(n + 10)}'`).join(',');
const FILE_NOT_SHOWN = 'This file cannot be shown right now';

const cleanUp = () =>
  sql(`
    DELETE FROM notice_read;
    DELETE FROM stored_file WHERE owner_type = 'NOTICE' OR purpose = 'NOTICE_FILE';
    DELETE FROM upload_attempt;
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.type LIKE 'NOTICE_%');
    DELETE FROM notification_request WHERE type LIKE 'NOTICE_%';
    DELETE FROM notice;
    DELETE FROM login_session WHERE member_id IN (${MEMBERS});
    DELETE FROM login_code;
    DELETE FROM flat_link WHERE member_id IN (${MEMBERS});
    DELETE FROM tenancy WHERE id = '${ID(31)}';
    DELETE FROM flat WHERE id = '${ID(30)}';
    DELETE FROM wing WHERE id = '${ID(29)}';
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id IN (${MEMBERS});
    DELETE FROM known_device; DELETE FROM person WHERE id IN ('${ID(1)}', '${ID(2)}', '${ID(3)}');
    UPDATE person SET language = 'en' WHERE mobile = '+91${ASHA}';
  `);

const AUDITED = "now(), 'e2e-f008', now(), 'e2e-f008', 0";
const COLUMNS = 'created_at, created_by, updated_at, updated_by, version';

test.beforeAll(() => {
  cleanUp();
  const member = (p: typeof KIRAN, role: string) => `
    INSERT INTO person (id, ${COLUMNS}, name, mobile, email, language) VALUES ('${ID(p.n)}', ${AUDITED}, '${p.name}', '+91${p.mobile}', '${emailOf(p.mobile)}', 'en');
    INSERT INTO society_member (id, society_id, ${COLUMNS}, person_id, roles, status, invited_at, invite_expires_at, activated_at)
    SELECT '${ID(p.n + 10)}', id, ${AUDITED}, '${ID(p.n)}', ARRAY['${role}']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM s;`;
  const link = (p: typeof KIRAN, relation: string, tenancy: string) => `
    INSERT INTO flat_link (id, society_id, ${COLUMNS}, flat_id, member_id, tenancy_id, relation, household, is_primary, moved_in_on)
    SELECT '${ID(p.n + 20)}', id, ${AUDITED}, '${ID(30)}', '${ID(p.n + 10)}', ${tenancy}, '${relation}', '${relation}', true, DATE '2024-01-01' FROM s;`;
  sql(`
    CREATE TEMP TABLE s AS SELECT m.society_id AS id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ASHA}' LIMIT 1;
    INSERT INTO wing (id, society_id, ${COLUMNS}, code, name) SELECT '${ID(29)}', id, ${AUDITED}, 'NW', 'Notice wing' FROM s;
    INSERT INTO flat (id, society_id, ${COLUMNS}, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT '${ID(30)}', id, ${AUDITED}, '${ID(29)}', '101', 1, 'TWO_BHK', 'RESIDENTIAL', 850, false FROM s;
    INSERT INTO tenancy (id, society_id, ${COLUMNS}, flat_id, moved_in_on) SELECT '${ID(31)}', id, ${AUDITED}, '${ID(30)}', DATE '2024-01-01' FROM s;
    ${member(KIRAN, 'COMMITTEE_MEMBER')} ${member(NEHA, 'OWNER')} ${member(OMAR, 'TENANT')}
    ${link(NEHA, 'OWNER', 'NULL')} ${link(OMAR, 'TENANT', `'${ID(31)}'`)}
  `);
});
test.afterAll(cleanUp);

const FILES = 'Files (optional)';

/** Fills the form of a new notice. */
async function fill(page: Page, title: string, category = 'WATER_ELECTRICITY') {
  await page.goto('/notices/new');
  await page.getByLabel('Title').fill(title);
  await page.getByLabel('Category').selectOption(category);
  await page.getByLabel('Text', { exact: true }).fill(TEXT);
}

const confirm = (page: Page, name: string) => page.getByRole('alertdialog').getByRole('button', { name }).click();

/** The login each window sent with its last request. */
const logins = new Map<Page, string>();

/** The answer to an address that somebody kept, asked with the present login of this window. */
const statusOf = async (page: Page, address: string): Promise<number> =>
  (await page.request.get(address, { headers: { Authorization: logins.get(page)! } })).status();

/** The content security policy of a page, without the value that is new in every answer (AC-13.8). */
async function policyOf(page: Page, path: string): Promise<string> {
  const response = await page.goto(path);
  return response!.headers()['content-security-policy']!.replace(/'nonce-[^']+'/g, "'nonce'");
}

async function open(browser: Browser, request: Parameters<typeof logIn>[1], who: typeof KIRAN, hosts: Set<string>) {
  const page = await logIn(browser, request, who);
  page.setDefaultTimeout(30_000);
  page.on('request', (r) => {
    if (/^(https?|wss?):/.test(r.url())) hosts.add(new URL(r.url()).origin);
    const login = r.headers().authorization;
    if (login) logins.set(page, login);
  });
  return page;
}

test('a notice with a picture and a PDF: published, read, downloaded, changed, withdrawn; the read receipts', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(600_000);
  const hosts = new Set<string>();
  // the first admin has logged in once, so she is a reader too
  await logInAsAdmin(page, request);
  const kiran = await open(browser, request, KIRAN, hosts);
  const neha = await open(browser, request, NEHA, hosts);
  const omar = await open(browser, request, OMAR, hosts);

  // write: a refused file stops the save, then a draft with a picture and a PDF
  await kiran.getByRole('link', { name: 'Notices' }).first().click();
  await expect(kiran.getByTestId('list-empty')).toHaveText(/No notices yet/);
  await fill(kiran, TITLE);
  await expect(kiran.getByTestId('pdf-warning')).toHaveCount(0);
  await test.step('a failed file blocks the save', async () => {
    // B-068 (F-009 AC-1.12 to 1.14): a good file chosen afterwards does not hide the failed one
    const files = kiran.getByTestId('upload-items').getByRole('listitem');
    const bad = { name: 'scan.pdf', mimeType: 'application/pdf', buffer: Buffer.from('<html></html>') };
    await kiran.getByLabel(FILES).setInputFiles([bad]);
    await expect(kiran.getByText('Only JPEG, PNG or PDF files are accepted.')).toBeVisible();
    await kiran.getByLabel(FILES).setInputFiles([{ ...bad, name: 'other.pdf', buffer: PDF }]);
    await expect(files).toContainText(['scan.pdf', 'PDF 1']);
    await expect(kiran.getByText('Uploading…')).toHaveCount(0);
    for (const button of ['Save as draft', 'Publish']) {
      await kiran.getByRole('button', { name: button }).click();
      await expect(files.first()).toContainText('This file was not uploaded. Remove it or choose it again.');
      await expect(kiran.getByRole('alertdialog')).toHaveCount(0);
      await expect(kiran).toHaveURL(/\/new$/);
    }
    await kiran.getByRole('button', { name: 'Remove scan.pdf' }).click();
    await kiran.getByRole('button', { name: 'Remove PDF 1' }).click();
    await expect(files).toHaveCount(0);
  });
  await kiran.getByLabel(FILES).setInputFiles([
    { name: 'IMG_1.jpg', mimeType: 'image/jpeg', buffer: await picture(kiran, 3000, 2000) },
    { name: 'Flat 302 legal notice.pdf', mimeType: 'application/pdf', buffer: PDF },
    { name: 'notice.pdf', mimeType: 'application/pdf', buffer: Buffer.from('<html></html>') },
  ]);
  await expect(kiran.getByText('Only JPEG, PNG or PDF files are accepted.')).toBeVisible();
  await expect(kiran.getByTestId('pdf-warning')).toHaveText(/^HSP does not check PDF files for viruses\./);
  await expect(kiran.getByRole('button', { name: 'Save as draft' })).toBeEnabled();
  await kiran.getByRole('button', { name: 'Save as draft' }).click();
  await expect(kiran.getByText('This file was not uploaded. Remove it or choose it again.')).toHaveCount(1);
  await checkScreen(kiran, 'f008-form-file-refused-en', RAW);
  await kiran.getByRole('button', { name: 'Remove notice.pdf' }).click();
  await kiran.getByRole('button', { name: 'Save as draft' }).click();
  await expect(kiran.getByTestId('notice-state')).toHaveText('Draft');
  const address = kiran.url();
  const id = address.split('/').pop()!;
  // a draft is nobody's but the managers': the feed is empty and the address gives nothing
  await neha.goto('/notices');
  await expect(neha.getByTestId('list-empty')).toBeVisible();
  await neha.goto(address);
  await expect(neha.getByTestId('notice-gone')).toBeVisible();

  // publish: Asha, Neha and Omar get the message, not the publisher (Q21)
  await kiran.getByRole('button', { name: 'Publish' }).click();
  await expect(kiran.getByRole('alertdialog')).toContainText(/This notice will be shown to \d+ people of /);
  await confirm(kiran, 'Publish');
  await expect(kiran.getByTestId('notice-state')).toHaveText('Published');
  await expect(kiran.getByTestId('read-line')).toHaveText(/^Read by 1 of \d+ people · 0 of 1 flats?$/);

  // the Owner: New, the text as typed, the picture, the PDF with its warning, no button of a manager
  await neha.goto('/notices');
  const card = neha.getByTestId('notice-card');
  await expect(card).toContainText('New');
  await expect(card).toContainText('1 picture · 1 PDF');
  await expect(neha.getByRole('link', { name: 'New notice' })).toHaveCount(0);
  await expect(neha.getByRole('link', { name: 'All notices' })).toHaveCount(0);
  await card.getByRole('link', { name: TITLE }).click();
  await expect(neha.getByTestId('notice-text')).toHaveText(TEXT);
  await expect(neha.getByTestId('notice-text').locator('*')).toHaveCount(0);
  const image = neha.getByRole('img', { name: 'Picture 1 of the notice' });
  await expect(image).toHaveAttribute('src', /^data:image\/jpeg;base64,/, { timeout: 20_000 });
  // the browser made it smaller before it was sent (AC-3.3)
  expect(await image.evaluate((i: HTMLImageElement) => [i.naturalWidth, i.naturalHeight])).toEqual([2000, 1333]);
  await expect(neha.getByText('Attached by the committee. HSP does not check files for viruses.')).toHaveCount(1);
  await expect(neha.getByRole('button', { name: /Remove|Change|Withdraw/ })).toHaveCount(0);
  const [download, fileRequest] = await Promise.all([
    neha.waitForEvent('download'),
    neha.waitForRequest((r) => r.method() === 'GET' && /\/files\//.test(r.url())),
    neha.getByRole('button', { name: 'Download PDF 2' }).click(),
  ]);
  expect(download.suggestedFilename()).toMatch(/^notice-\d{4}-\d{2}-\d{2}-2\.pdf$/);
  expect(readFileSync(await download.path()).equals(PDF)).toBe(true);
  await neha.getByRole('link', { name: 'Back to notices' }).click();
  await expect(card).toBeVisible();
  await expect(card).not.toContainText('New');

  // when the storage does not answer the text is still there (AC-9.9); the browser gets the answer the server gives then (NoticeFilesIT)
  await omar.route('**/files/**', (route) =>
    route.fulfill({
      status: 503,
      contentType: 'application/problem+json',
      body: '{"code":"FILE_STORAGE_UNAVAILABLE"}',
    }),
  );
  await omar.goto(address);
  await expect(omar.getByTestId('notice-text')).toBeVisible();
  await expect(omar.getByTestId('file-1').getByText(FILE_NOT_SHOWN)).toBeVisible();
  await omar.getByRole('button', { name: 'Download PDF 2' }).click();
  await expect(omar.getByTestId('file-2').getByText(FILE_NOT_SHOWN)).toBeVisible();
  await omar.goto('/notices/new');
  await expect(omar.getByLabel('Title')).toHaveCount(0);

  // the committee sees who read it
  await kiran.goto(`${address}/reads`);
  await expect(kiran.getByTestId('read-line')).toHaveText(/^Read by 3 of \d+ people · 1 of 1 flats?$/);
  await expect(kiran.getByRole('row', { name: /Neha Rane/ })).toContainText(/Read \d/);
  await expect(kiran.locator('main')).not.toContainText('90000');

  // change: "Updated", and Neha read it before that
  await kiran.goto(`${address}/edit`);
  await expect(kiran.getByLabel('Title')).toHaveValue(TITLE);
  await kiran.getByLabel('Title').fill(LONG_TITLE);
  await kiran.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(kiran.getByTestId('notice-line')).toContainText('Updated');
  await kiran.goto(`${address}/reads`);
  await expect(kiran.getByTestId('read-line')).toContainText('(2 of them before the last update)');
  await expect(kiran.getByRole('row', { name: /Neha Rane/ })).toContainText('before the last update');

  // a second draft, so that "All notices" has more than one status
  await fill(kiran, 'Draft of the meeting', 'MEETINGS');
  await kiran.getByRole('button', { name: 'Save as draft' }).click();
  await expect(kiran.getByTestId('notice-state')).toHaveText('Draft');
  const draft = kiran.url();

  // every screen in three languages at both widths (AC-8.8, 13.7)
  for (const lang of ['en', 'hi', 'mr']) {
    await setLanguage(neha, NEHA.mobile, lang);
    await neha.goto('/notices');
    await expect(card).toContainText(LONG_TITLE);
    await checkScreen(neha, `f008-s50-feed-owner-${lang}`, RAW);
    await neha.goto(address);
    await expect(neha.locator('img[src^="data:image/jpeg"]')).toHaveCount(1, { timeout: 20_000 });
    await checkScreen(neha, `f008-s51-notice-owner-${lang}`, RAW);
    await setLanguage(kiran, KIRAN.mobile, lang);
    for (const [name, url, ready] of [
      ['s50-feed-manager', '/notices', 'notice-card'],
      ['s51-notice-manager', address, 'read-line'],
      ['s51-draft', draft, 'notice-state'],
      ['s53-change', `${address}/edit`, 'pdf-warning'],
      ['s54-reads', `${address}/reads`, 'read-line'],
    ] as const) {
      await kiran.goto(url);
      await expect(kiran.getByTestId(ready).first()).toBeVisible();
      if (name === 's51-notice-manager')
        await expect(kiran.locator('img[src^="data:image/jpeg"]')).toHaveCount(1, { timeout: 20_000 });
      await checkScreen(kiran, `f008-${name}-${lang}`, RAW);
    }
    await kiran.goto('/notices/all');
    await expect(kiran.getByRole('link', { name: LONG_TITLE })).toBeVisible();
    await checkScreen(kiran, `f008-s52-all-${lang}`, RAW);
    await kiran.goto('/notices/new');
    await kiran.locator('button[type=submit]').click();
    await expect(kiran.locator('form [role=alert]').first()).toBeVisible();
    await checkScreen(kiran, `f008-s53-new-errors-${lang}`, RAW);
  }
  await setLanguage(kiran, KIRAN.mobile, 'en');
  await setLanguage(neha, NEHA.mobile, 'en');

  // a file taken away cannot be opened from that moment (AC-3.7); the kept address of the file is the server's own
  expect(await statusOf(neha, fileRequest.url())).toBe(200);
  await kiran.goto(address);
  await kiran.getByRole('button', { name: 'Remove file: PDF 2' }).click();
  await checkScreen(kiran, 'f008-s51-remove-file-en', RAW);
  await confirm(kiran, 'Remove file');
  await expect(kiran.getByTestId('file-2')).toHaveCount(0);
  await expect(kiran.getByTestId('file-1')).toBeVisible();
  expect(await statusOf(neha, fileRequest.url())).toBe(404);
  expect(sql(`SELECT status FROM stored_file WHERE owner_id = '${id}' AND kind = 'PDF'`)).toMatch(/^(REMOVED|PURGED)$/);

  // withdraw: the page and the picture that the Owner kept are gone, the manager still sees both
  await neha.goto(address);
  await expect(neha.getByTestId('file-1')).toBeVisible();
  const kept = `${API}/api/v1/notices/${id}/files/${sql(`SELECT id FROM stored_file WHERE owner_id = '${id}' AND kind = 'JPEG'`)}`;
  expect(await statusOf(neha, kept)).toBe(200);
  await kiran.getByRole('button', { name: 'Withdraw' }).click();
  await kiran.getByRole('alertdialog').getByRole('textbox').fill('wrong day');
  await confirm(kiran, 'Withdraw');
  await expect(kiran.getByTestId('notice-state')).toHaveText('Withdrawn');
  await expect(kiran.getByRole('button', { name: 'Remove file: Picture 1' })).toBeVisible();
  await expect(kiran.getByRole('link', { name: 'Change' })).toHaveCount(0);
  expect(await statusOf(neha, kept)).toBe(404);
  expect(await statusOf(kiran, kept)).toBe(200);
  await neha.reload();
  await expect(neha.getByTestId('notice-gone')).toHaveText('This is no longer available');
  await neha.goto('/notices');
  await expect(neha.getByTestId('list-empty')).toBeVisible();

  // the content security policy is the one of the other pages, and nothing else was asked than the web app and the API (AC-13.8, 9.8)
  expect(await policyOf(kiran, '/notices')).toBe(await policyOf(kiran, '/expenses'));
  expect([...hosts].sort()).toEqual([new URL(WEB).origin, new URL(API).origin].sort());
  for (const p of [kiran, neha, omar]) await p.context().close();
});
