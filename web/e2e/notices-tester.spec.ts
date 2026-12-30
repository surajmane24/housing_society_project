import type { Browser, Page } from '@playwright/test';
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
  shot,
  test,
} from './support';

/**
 * F-008, tester: what goes wrong in the real browser. Uploads that fail, a lost answer, a double click, two managers with the same page, the limits of
 * pins and Urgent, hostile text on every screen, people without access, a page that stays open while the access ends, and times in India for a reader
 * who is abroad. Empties the notices of the test database before and after (never a real one, see `db.ts`).
 */
const ID = (n: number) => `f0085000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const person = (n: number, name: string) => ({ n, name, mobile: `900000085${n}`, digits: `91900000085${n}` });
const MIRA = person(1, 'Mira Sethi');
const ROHAN = person(2, 'Rohan Pai');
const TARA = person(3, 'Tara Gill');
const UDAY = person(4, 'Uday Nair');
const VEENA = person(5, 'Veena Das');
const ALL = [MIRA, ROHAN, TARA, UDAY, VEENA];
const ASHA = '9000000101';
const MEMBERS = ALL.map((p) => `'${ID(p.n + 10)}'`).join(',');
const RAW = /\b(notices|noticeCategory|noticeState|files|menu|validation|errors|common|notifications)\.[a-zA-Z.]+\b/;
const NOT_UPLOADED = 'This file was not uploaded. Remove it or choose it again.';
const CHANGED = 'This notice was changed by someone else. Please open it again.';
const HOSTILE_TITLE = '<img src=x onerror=alert(1)> **bold**';
const HOSTILE =
  '<script>alert(1)</script>\n<b>bold</b> [pay here](http://example.test)\nhttps://example.test/pay javascript:alert(1)\n=1+1 {{title}} 022 5550 1234';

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
    DELETE FROM flat WHERE id IN ('${ID(40)}', '${ID(41)}');
    DELETE FROM wing WHERE id = '${ID(29)}';
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id IN (${MEMBERS});
    DELETE FROM known_device; DELETE FROM person WHERE id IN (${ALL.map((p) => `'${ID(p.n)}'`).join(',')});
    UPDATE person SET language = 'en' WHERE mobile = '+91${ASHA}';
  `);

const AUDITED = "now(), 'e2e-f008t', now(), 'e2e-f008t', 0";
const COLUMNS = 'created_at, created_by, updated_at, updated_by, version';

test.beforeEach(() => {
  cleanUp();
  const member = (p: typeof MIRA, role: string) => `
    INSERT INTO person (id, ${COLUMNS}, name, mobile, email, language) VALUES ('${ID(p.n)}', ${AUDITED}, '${p.name}', '+91${p.mobile}', '${emailOf(p.mobile)}', 'en');
    INSERT INTO society_member (id, society_id, ${COLUMNS}, person_id, roles, status, invited_at, invite_expires_at, activated_at)
    SELECT '${ID(p.n + 10)}', id, ${AUDITED}, '${ID(p.n)}', ARRAY['${role}']::varchar[], 'ACTIVE', now(), now() + interval '30 days', now() FROM s;`;
  const link = (n: number, p: typeof MIRA, flat: number, relation: string, tenancy = 'NULL') => `
    INSERT INTO flat_link (id, society_id, ${COLUMNS}, flat_id, member_id, tenancy_id, relation, household, is_primary, moved_in_on)
    SELECT '${ID(n)}', id, ${AUDITED}, '${ID(flat)}', '${ID(p.n + 10)}', ${tenancy}, '${relation}', '${relation}', true, DATE '2024-01-01' FROM s;`;
  const flat = (id: number, number: string) => `
    INSERT INTO flat (id, society_id, ${COLUMNS}, wing_id, number, floor, type, use, area, owner_lives_here)
    SELECT '${ID(id)}', id, ${AUDITED}, '${ID(29)}', '${number}', 2, 'TWO_BHK', 'RESIDENTIAL', 850, false FROM s;`;
  sql(`
    CREATE TEMP TABLE s AS SELECT m.society_id AS id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ASHA}' LIMIT 1;
    INSERT INTO wing (id, society_id, ${COLUMNS}, code, name) SELECT '${ID(29)}', id, ${AUDITED}, 'NQ', 'Notice tester' FROM s;
    ${flat(40, '201')} ${flat(41, '202')}
    INSERT INTO tenancy (id, society_id, ${COLUMNS}, flat_id, moved_in_on) SELECT '${ID(31)}', id, ${AUDITED}, '${ID(40)}', DATE '2024-01-01' FROM s;
    ${member(MIRA, 'COMMITTEE_MEMBER')} ${member(ROHAN, 'OWNER')} ${member(TARA, 'TREASURER')} ${member(UDAY, 'OWNER')} ${member(VEENA, 'TENANT')}
    ${link(21, ROHAN, 40, 'OWNER')} ${link(22, ROHAN, 41, 'OWNER')} ${link(23, VEENA, 40, 'TENANT', `'${ID(31)}'`)}
  `);
});
test.afterAll(cleanUp);

const notices = () => Number(sql('SELECT count(*) FROM notice'));
const messages = () => Number(sql("SELECT count(*) FROM notification_request WHERE type LIKE 'NOTICE_%'"));
const confirm = (page: Page, name: string) => page.getByRole('alertdialog').getByRole('button', { name }).click();
const file = (name: string) => ({ name, mimeType: 'application/pdf', buffer: Buffer.concat([PDF, Buffer.from(name)]) });
const UPLOAD = `${API}/api/v1/notice-files`;
const SAVE = `${API}/api/v1/notices`;

async function open(browser: Browser, request: Parameters<typeof logIn>[1], who: typeof MIRA) {
  const page = await logIn(browser, request, who);
  page.setDefaultTimeout(30_000);
  return page;
}

async function fill(page: Page, title: string, text = 'Some text') {
  await page.goto('/notices/new');
  await page.getByLabel('Title').fill(title);
  await page.getByLabel('Category').selectOption('GENERAL');
  await page.getByLabel('Text', { exact: true }).fill(text);
}

async function publish(page: Page, title: string, text?: string) {
  await fill(page, title, text);
  await page.getByRole('button', { name: 'Publish' }).click();
  await confirm(page, 'Publish');
  await expect(page.getByTestId('notice-state')).toHaveText('Published');
  return page.url();
}

test('uploads that fail stop "Save" and "Publish"; a lost answer and a double click make one notice', async ({
  browser,
  request,
}) => {
  test.setTimeout(240_000);
  const mira = await open(browser, request, MIRA);
  const down = () =>
    mira.route(UPLOAD, (route) =>
      route.fulfill({
        status: 503,
        contentType: 'application/problem+json',
        headers: { 'access-control-allow-origin': '*' },
        body: JSON.stringify({ status: 503, code: 'FILE_STORAGE_UNAVAILABLE' }),
      }),
    );

  // AC-1.16, 3.8, 3.9: nothing is saved, published or asked; every value stays
  await fill(mira, 'With a circular');
  await down();
  await mira.getByLabel('Files (optional)').setInputFiles([file('circular.pdf')]);
  await expect(mira.getByText('Files cannot be saved right now. Please try again.')).toBeVisible();
  for (const button of ['Save as draft', 'Publish']) {
    await mira.getByRole('button', { name: button }).click();
    await expect(mira.getByText(NOT_UPLOADED)).toBeVisible();
    await expect(mira.getByRole('alertdialog')).toHaveCount(0);
  }
  await expect(mira.getByLabel('Title')).toHaveValue('With a circular');
  await expect(mira.getByLabel('Text', { exact: true })).toHaveValue('Some text');
  expect(notices()).toBe(0);
  await checkScreen(mira, 'f008t-upload-failed-en', RAW);

  // a lost connection is the same as a refusal
  await mira.unroute(UPLOAD);
  await mira.route(UPLOAD, (route) => route.abort());
  await mira.getByLabel('Files (optional)').setInputFiles([file('circular.pdf')]);
  await expect(mira.getByTestId('upload-items').getByRole('alert')).toBeVisible();
  await mira.getByRole('button', { name: 'Save as draft' }).click();
  await expect(mira.getByText(NOT_UPLOADED)).toBeVisible();
  expect(notices()).toBe(0);

  // chosen again and arrived (AC-1.14); the answer of the publish is lost, and the second try finds the notice of the first (AC-2.7, 4.4)
  await mira.unroute(UPLOAD);
  await mira.getByLabel('Files (optional)').setInputFiles([file('circular.pdf')]);
  await expect(mira.getByRole('button', { name: 'Remove PDF 1' })).toBeVisible();
  await expect(mira.getByText(NOT_UPLOADED)).toHaveCount(0);
  await mira.route(
    SAVE,
    async (route) => {
      await route.fetch();
      await route.abort();
    },
    { times: 1 },
  );
  await mira.getByRole('button', { name: 'Publish' }).click();
  await confirm(mira, 'Publish');
  await expect(mira.getByTestId('notice-failure')).toBeVisible();
  await expect(mira.getByLabel('Title')).toHaveValue('With a circular');
  expect(notices()).toBe(1);
  await mira.getByRole('button', { name: 'Publish' }).click();
  await mira.getByRole('alertdialog').getByRole('button', { name: 'Publish' }).dblclick({ noWaitAfter: true });
  await expect(mira.getByTestId('notice-state')).toHaveText('Published');
  await expect(mira.getByTestId('file-1')).toBeVisible();
  expect(notices()).toBe(1);
  expect(messages()).toBe(1);

  // "Save as draft" pressed twice (AC-2.7)
  await fill(mira, 'Pressed twice');
  await mira.getByRole('button', { name: 'Save as draft' }).dblclick({ noWaitAfter: true });
  await expect(mira.getByTestId('notice-state')).toHaveText('Draft');
  expect(notices()).toBe(2);
  expect(messages()).toBe(1);
  await mira.context().close();
});

test('two managers with the same page, three pins, three Urgent notices', async ({ page, browser, request }) => {
  test.setTimeout(300_000);
  page.setDefaultTimeout(30_000);
  await logInAsAdmin(page, request);
  const mira = await open(browser, request, MIRA);

  // AC-2.5: both have the draft open; the first save wins and nothing of the second is stored
  await fill(mira, 'Shared draft');
  await mira.getByRole('button', { name: 'Save as draft' }).click();
  await expect(mira.getByTestId('notice-state')).toHaveText('Draft');
  const draft = mira.url();
  for (const p of [page, mira]) {
    await p.goto(`${draft}/edit`);
    await expect(p.getByLabel('Title')).toHaveValue('Shared draft');
  }
  await page.getByLabel('Title').fill('Title of Asha');
  await page.getByRole('button', { name: 'Save as draft' }).click();
  await expect(page.getByTestId('notice-title')).toHaveText('Title of Asha');
  await mira.getByLabel('Title').fill('Title of Mira');
  await mira.getByRole('button', { name: 'Save as draft' }).click();
  await expect(mira.getByTestId('notice-failure')).toContainText(CHANGED);
  expect(sql('SELECT title FROM notice')).toBe('Title of Asha');

  // AC-4.4: both read the question; the second one reads that it is published, and there is one message
  for (const p of [page, mira]) {
    await p.goto(draft);
    await p.getByRole('button', { name: 'Publish' }).click();
    await expect(p.getByRole('alertdialog')).toBeVisible();
  }
  await confirm(page, 'Publish');
  await expect(page.getByTestId('notice-state')).toHaveText('Published');
  await confirm(mira, 'Publish');
  await expect(mira.getByTestId('notice-failure')).toHaveText('This notice is already published.');
  await expect(mira.getByTestId('notice-state')).toHaveText('Published');
  expect(messages()).toBe(1);

  // AC-6.8: a change that is typed while the notice is withdrawn
  await mira.goto(`${draft}/edit`);
  await mira.getByLabel('Title').fill('Too late');
  await page.getByRole('button', { name: 'Withdraw' }).click();
  await page.getByRole('alertdialog').getByRole('textbox').fill('four');
  await confirm(page, 'Withdraw');
  await expect(page.getByRole('alertdialog')).toBeVisible();
  await page.getByRole('alertdialog').getByRole('textbox').fill('wrong day');
  await confirm(page, 'Withdraw');
  await expect(page.getByTestId('notice-state')).toHaveText('Withdrawn');
  await mira.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(mira.getByTestId('notice-failure')).toContainText(CHANGED);
  expect(sql('SELECT title FROM notice')).toBe('Title of Asha');

  // AC-5.1 to 5.3, 5.8: the fourth pin is refused; after one is unpinned it goes
  const urls: string[] = [];
  for (const title of ['One', 'Two', 'Three', 'Four']) urls.push(await publish(mira, `Notice ${title}`));
  for (const url of urls.slice(0, 3)) {
    await mira.goto(url);
    await mira.getByRole('button', { name: 'Pin', exact: true }).click();
    await expect(mira.getByRole('button', { name: 'Unpin' })).toBeVisible();
  }
  await mira.goto(urls[3]!);
  await mira.getByRole('button', { name: 'Pin', exact: true }).click();
  await expect(mira.getByTestId('notice-failure')).toHaveText('At most 3 notices can be pinned. Unpin one first.');
  await mira.goto('/notices');
  const titles = () => mira.getByTestId('notice-card').getByRole('heading').allTextContents();
  await expect.poll(titles).toEqual(['Notice Three', 'Notice Two', 'Notice One', 'Notice Four']);
  await mira.goto(urls[2]!);
  await mira.getByRole('button', { name: 'Unpin' }).click();
  await expect(mira.getByRole('button', { name: 'Pin', exact: true })).toBeVisible();
  await expect(mira.getByTestId('notice-line')).not.toContainText('Updated');
  await mira.goto('/notices');
  await expect.poll(titles).toEqual(['Notice Two', 'Notice One', 'Notice Four', 'Notice Three']);

  // AC-4.5, 4.6: the words of the question, the fourth Urgent, and the way out without the mark
  for (const n of [1, 2, 3]) {
    await fill(mira, `Urgent ${n}`);
    await mira.getByLabel('Publish as Urgent').check();
    await mira.getByRole('button', { name: 'Publish' }).click();
    await expect(mira.getByRole('alertdialog')).toContainText(
      /Urgent: \d+ people get a push message at once, also at night and also when they switched off push messages for notices\./,
    );
    await confirm(mira, 'Publish');
    await expect(mira.getByTestId('notice-marks')).toContainText('Urgent');
  }
  await fill(mira, 'Urgent 4');
  await mira.getByLabel('Publish as Urgent').check();
  await mira.getByRole('button', { name: 'Publish' }).click();
  await expect(mira.getByTestId('notice-failure')).toHaveText(
    /^At most 3 Urgent notices in 24 hours\. The next one is possible after \d{2}-[A-Z][a-z]{2}-\d{4}, \d{1,2}:\d{2} [AP]M\.$/,
  );
  await shot(mira, 'f008t-urgent-limit');
  await mira.getByLabel('Publish as Urgent').uncheck();
  await mira.getByRole('button', { name: 'Publish' }).click();
  await confirm(mira, 'Publish');
  await expect(mira.getByTestId('notice-state')).toHaveText('Published');
  await expect(mira.getByTestId('notice-marks')).toHaveCount(0);
  await mira.context().close();
});

test('who reads and who does not: hostile text, no flat, Treasurer, an old page, the receipts', async ({
  browser,
  request,
}) => {
  test.setTimeout(300_000);
  const dialogs: string[] = [];
  const mira = await open(browser, request, MIRA);
  const rohan = await open(browser, request, ROHAN);
  const tara = await open(browser, request, TARA);
  const uday = await open(browser, request, UDAY);
  const veena = await open(browser, request, VEENA);
  for (const p of [mira, rohan, tara, uday, veena])
    p.on('dialog', (d) => {
      dialogs.push(d.message());
      void d.dismiss();
    });

  await fill(mira, HOSTILE_TITLE, HOSTILE);
  await mira
    .getByLabel('Files (optional)')
    .setInputFiles([
      { name: 'IMG_2.jpg', mimeType: 'image/jpeg', buffer: await picture(mira, 800, 600) },
      file('Flat 302.pdf'),
    ]);
  await expect(mira.getByRole('button', { name: 'Remove PDF 2' })).toBeVisible();
  await mira.getByRole('button', { name: 'Publish' }).click();
  await confirm(mira, 'Publish');
  await expect(mira.getByTestId('notice-state')).toHaveText('Published');
  const url = mira.url();
  const id = url.split('/').pop()!;

  // AC-9.2, 2.4: the characters as typed on every screen; no element, no link of the text, no dialog
  await rohan.goto('/notices');
  const card = rohan.getByTestId('notice-card');
  await expect(card.getByRole('heading')).toHaveText(HOSTILE_TITLE);
  await expect(card).toContainText('<script>alert(1)</script> <b>bold</b>');
  await expect(card.getByRole('link')).toHaveCount(1);
  await expect(card.locator('img, script, b, strong')).toHaveCount(0);
  await card.getByRole('link').click();
  expect(await rohan.getByTestId('notice-text').evaluate((e) => e.textContent)).toBe(HOSTILE);
  await expect(rohan.locator('article a')).toHaveCount(1); // "Back to notices"
  await expect(rohan.getByTestId('notice-line')).toContainText('From the committee of Green Meadows Society');
  await expect(rohan.locator('main')).not.toContainText(MIRA.name);
  await expect(rohan.getByText('The committee can see that you opened this notice.')).toBeVisible();
  for (const path of ['/notices/all', url, `${url}/edit`, `${url}/reads`]) {
    await mira.goto(path);
    await expect(mira.locator('main')).toContainText(/Published|Change notice|Read receipts/);
    await expect(mira.locator('main img[src="x"], main script, main b')).toHaveCount(0);
  }
  expect(dialogs).toEqual([]);

  // AC-7.5, 11.6: the Treasurer reads like a resident
  await tara.goto('/notices');
  await expect(tara.getByTestId('notice-card')).toHaveCount(1);
  await expect(tara.getByRole('link', { name: /New notice|All notices/ })).toHaveCount(0);
  for (const path of ['/notices/all', '/notices/new', `${url}/edit`, `${url}/reads`]) {
    for (const p of [tara, rohan]) {
      await p.goto(path);
      await expect(p.getByTestId('forbidden')).toBeVisible();
    }
  }
  await tara.goto(url);
  await expect(tara.getByTestId('notice-text')).toBeVisible();
  await expect(tara.getByTestId('read-line')).toHaveCount(0);
  await expect(tara.getByTestId('notice-managers')).toHaveCount(0);

  // AC-10.4: a role without a flat, on the feed and at a kept address
  for (const path of ['/notices', url]) {
    await uday.goto(path);
    await expect(uday.getByTestId('notices-not-linked')).toContainText(
      'Notices appear here once the committee has linked you to your flat.',
    );
    await expect(uday.locator('main')).not.toContainText('bold');
  }
  await shot(uday, 'f008t-not-linked');

  // AC-11.2, 11.4: one row for two flats, no flat for a committee person, the filters
  await mira.goto(`${url}/reads`);
  await expect(mira.getByTestId('read-line')).toHaveText(/^Read by 3 of \d+ people · 2 of 2 flats$/);
  await expect(mira.getByRole('row', { name: /Rohan Pai/ })).toHaveCount(1);
  await expect(mira.getByRole('row', { name: /Rohan Pai/ })).toContainText('NQ-201, NQ-202');
  await expect(mira.getByRole('row', { name: /Tara Gill/ })).toContainText(/—.*Committee|Committee/);
  await expect(mira.getByRole('row', { name: /Uday Nair/ })).toHaveCount(0);
  await mira.getByLabel('Show').selectOption({ label: 'Not read' });
  await expect(mira.getByRole('row', { name: /Veena Das/ })).toContainText('Not read');
  await expect(mira.getByRole('row', { name: /Rohan Pai/ })).toHaveCount(0);

  // AC-10.3, 10.9: the page and the picture are open while the last link ends; the next request gives nothing
  await veena.goto(url);
  await expect(veena.getByTestId('file-1').getByRole('img')).toBeVisible({ timeout: 20_000 });
  sql(`UPDATE flat_link SET moved_out_on = CURRENT_DATE, end_reason = 'MOVED_OUT' WHERE id = '${ID(23)}'`);
  await veena.getByRole('button', { name: 'Download PDF 2' }).click();
  await expect(veena.getByTestId('file-2')).toContainText('This file cannot be shown right now');
  await veena.goto('/notices');
  await expect(veena.getByTestId('notices-not-linked')).toBeVisible();
  await veena.goto(url);
  await expect(veena.getByTestId('notices-not-linked')).toBeVisible();

  // AC-5.5: the last day was yesterday
  await rohan.goto(url);
  await expect(rohan.getByTestId('notice-text')).toBeVisible();
  sql(`UPDATE notice SET show_until = (now() AT TIME ZONE 'Asia/Kolkata')::date - 1 WHERE id = '${id}'`);
  await rohan.getByRole('button', { name: 'Download PDF 2' }).click();
  await expect(rohan.getByTestId('file-2')).toContainText('This file cannot be shown right now');
  await rohan.reload();
  await expect(rohan.getByTestId('notice-gone')).toBeVisible();
  await expect(rohan.locator('main')).not.toContainText('bold');
  await mira.goto(url);
  await expect(mira.getByTestId('notice-state')).toHaveText('Expired');
  await expect(mira.getByTestId('read-line')).toBeVisible();
  for (const p of [mira, rohan, tara, uday, veena]) await p.context().close();
});

test('"Open" in the inbox, the way through the login, and times in India for a reader who is abroad', async ({
  browser,
  request,
}) => {
  test.setTimeout(240_000);
  const mira = await open(browser, request, MIRA);
  const url = await publish(mira, 'Night work', 'Lift closed');
  const id = url.split('/').pop()!;
  sql(
    `UPDATE notice SET published_at = '2026-12-01 19:45:00+00', created_at = '2026-12-01 19:40:00+00' WHERE id = '${id}'`,
  );
  const rohan = await open(browser, request, ROHAN);

  // AC-12.1, 9.4, 9.10: the item, "Open", the notice; the item is read then
  const item = () =>
    sql(
      `SELECT id || ' ' || (read_at IS NOT NULL) FROM inbox_item WHERE source_id = '${id}' AND recipient_member_id = '${ID(12)}'`,
    );
  await expect.poll(item, { timeout: 60_000 }).toMatch(/ false$/);
  await rohan.goto('/notifications');
  await rohan.getByRole('link', { name: /New notice: Night work/ }).click();
  await expect(rohan.getByTestId('inbox-item-body')).toBeVisible();
  expect(sql(`SELECT count(*) FROM notice_read WHERE notice_id = '${id}' AND member_id = '${ID(12)}'`)).toBe('0');
  await rohan.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(rohan.getByTestId('notice-text')).toHaveText('Lift closed');
  expect(sql(`SELECT count(*) FROM notice_read WHERE notice_id = '${id}' AND member_id = '${ID(12)}'`)).toBe('1');
  expect(item()).toMatch(/ true$/);

  // a kept address without a login: the login first, then the notice, with the times of India
  const context = await browser.newContext({ baseURL: new URL(url).origin, timezoneId: 'America/New_York' });
  const abroad = await context.newPage();
  await abroad.goto(url);
  await expect(abroad).toHaveURL(/\/login\?next=/);
  await expect(abroad.locator('body')).not.toContainText('Night work');
  await context.addCookies(await rohan.context().cookies());
  await abroad.goto(url);
  await expect(abroad.getByTestId('notice-line')).toContainText('02-Dec-2026, 1:15 AM');
  await abroad.goto('/notices');
  await expect(abroad.getByTestId('notice-card')).toContainText('02-Dec-2026');
  await context.close();

  // AC-6.6: withdrawn, the item says so and shows nothing of the notice; in Hindi and Marathi without a raw key
  await mira.goto(url);
  await mira.getByRole('button', { name: 'Withdraw' }).click();
  await mira.getByRole('alertdialog').getByRole('textbox').fill('wrong day');
  await confirm(mira, 'Withdraw');
  await expect(mira.getByTestId('notice-state')).toHaveText('Withdrawn');
  await rohan.goto(`/notifications/${item().split(' ')[0]}`);
  await expect(rohan.getByText('This is no longer available.')).toBeVisible();
  await expect(rohan.getByRole('link', { name: 'Open', exact: true })).toHaveCount(0);
  await expect(rohan.locator('main')).not.toContainText('Lift closed');
  for (const lang of ['hi', 'mr']) {
    await setLanguage(rohan, ROHAN.mobile, lang);
    await rohan.goto(url);
    await expect(rohan.getByTestId('notice-gone')).toBeVisible();
    await checkScreen(rohan, `f008t-gone-${lang}`, RAW);
  }
  await rohan.context().close();
  await mira.context().close();
});
