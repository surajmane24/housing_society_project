import type { Page } from '@playwright/test';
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
 * F-007 (S-45 to S-49) in the real browser: a bill with a turned photo that carries a place, a PDF and a picture of 4,000 x 3,000; list, summary,
 * change, cancel; the approval by a second person who comes from his Inbox; every screen at 1280 and 390 px in English, Hindi and Marathi.
 * The watcher of `support.ts` fails the test on any content security policy violation. Leaves the data as it found it.
 */
const ASHA = '9000000101';
const MEERA = { mobile: '9000000701', digits: '919000000701' };
const PERSON = 'f0070000-0000-4000-8000-000000000701';
const MEMBER = 'f0070000-0000-4000-8000-000000000702';
const RAW = /\b(expenses|files|menu|validation|errors|common|notifications)\.[a-zA-Z.]+\b/;

const cleanUp = () =>
  sql(`
    DELETE FROM expense_settings;
    DELETE FROM stored_file;
    DELETE FROM upload_attempt;
    DELETE FROM expense;
    DELETE FROM inbox_item WHERE notification_id IN (SELECT n.id FROM notification n WHERE n.type LIKE 'EXPENSE_%');
    DELETE FROM notification_request WHERE type LIKE 'EXPENSE_%';
    DELETE FROM login_session WHERE member_id = '${MEMBER}';
    DELETE FROM login_code;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE id = '${MEMBER}';
    DELETE FROM known_device; DELETE FROM person WHERE id = '${PERSON}';
    UPDATE person SET language = 'en' WHERE mobile = '+91${ASHA}';
  `);

test.beforeAll(() => {
  cleanUp();
  sql(`
    INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
    VALUES ('${PERSON}', now(), 'e2e-f007', now(), 'e2e-f007', 0, 'Meera Joshi', '+91${MEERA.mobile}', '${emailOf(MEERA.digits)}', 'en');
    INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status, invited_at,
                                invite_expires_at, activated_at)
    SELECT '${MEMBER}', m.society_id, now(), 'e2e-f007', now(), 'e2e-f007', 0, '${PERSON}', ARRAY['TREASURER']::varchar[], 'ACTIVE', now(),
           now() + interval '30 days', now()
    FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ASHA}' LIMIT 1;
  `);
});
test.afterAll(cleanUp);

/** What a phone adds: "turn me by 90 degrees" and the place where the photo was taken (18° 31' N). */
function withPlaceAndTurn(jpeg: Buffer): Buffer {
  const entry = (tag: number, type: number, count: number, value: number) => {
    const b = Buffer.alloc(12);
    b.writeUInt16BE(tag, 0);
    b.writeUInt16BE(type, 2);
    b.writeUInt32BE(count, 4);
    if (type === 3) b.writeUInt16BE(value, 8);
    else b.writeUInt32BE(value, 8);
    return b;
  };
  const u16 = (n: number) => Buffer.from([n >> 8, n & 255]);
  const none = Buffer.alloc(4);
  const north = Buffer.concat([u16(1), u16(2), Buffer.from([0, 0, 0, 2]), Buffer.from('N\0\0\0', 'latin1')]);
  const degrees = Buffer.alloc(24);
  [18, 1, 31, 1, 0, 1].forEach((n, i) => degrees.writeUInt32BE(n, i * 4));
  const tiff = Buffer.concat([
    Buffer.from('MM\0*\0\0\0\x08', 'latin1'),
    u16(2), // orientation 6, and where the GPS part starts: 8 + 2 + 24 + 4 = 38
    entry(0x0112, 3, 1, 6),
    entry(0x8825, 4, 1, 38),
    none,
    u16(2), // the latitude stands behind this part: 38 + 2 + 24 + 4 = 68
    north,
    entry(2, 5, 3, 68),
    none,
    degrees,
  ]);
  const body = Buffer.concat([Buffer.from('Exif\0\0', 'latin1'), tiff]);
  return Buffer.concat([jpeg.subarray(0, 2), Buffer.from([0xff, 0xe1]), u16(body.length + 2), body, jpeg.subarray(2)]);
}

/** Fills the form of a new expense; the date stays today. */
async function fill(page: Page, category: string, vendor: string, amount: string) {
  await page.goto('/expenses/new');
  await page.getByLabel('Category').selectOption(category);
  await page.getByLabel('Paid to').fill(vendor);
  await page.getByLabel('Amount (₹)').fill(amount);
}

test('a bill with photos and a PDF, list, summary, change, cancel, and the approval by a second person', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(400_000);
  page.setDefaultTimeout(30_000);
  const hosts = new Set<string>();
  const watchHosts = (p: Page) =>
    p.on('request', (r) => {
      if (/^(https?|wss?):/.test(r.url())) hosts.add(new URL(r.url()).origin);
    });
  watchHosts(page);
  await logInAsAdmin(page, request);

  // enter: a small turned photo with a place, a PDF with a telling name, a large picture, and a file that is no picture
  const turned = withPlaceAndTurn(await picture(page, 400, 300));
  expect(turned.includes('Exif')).toBe(true);
  const large = await picture(page, 4000, 3000);
  await page.getByRole('link', { name: 'Expenses' }).first().click();
  await expect(page.getByTestId('list-empty')).toBeVisible();
  await fill(page, 'REPAIRS_MAINTENANCE', 'Sharma Electricals', '12500.50');
  await expect(page.getByTestId('will-wait')).toHaveCount(0);
  await test.step('a failed file blocks the save', async () => {
    // B-068 (F-009 AC-1.12 to 1.14): a good file chosen afterwards does not hide the failed one
    const files = page.getByTestId('upload-items').getByRole('listitem');
    const bad = { name: 'scan.pdf', mimeType: 'application/pdf', buffer: Buffer.from('<html></html>') };
    await page.getByLabel('Bill files').setInputFiles([bad]);
    await expect(page.getByText('Only JPEG, PNG or PDF files are accepted.')).toBeVisible();
    await page.getByLabel('Bill files').setInputFiles([{ ...bad, name: 'other.pdf', buffer: PDF }]);
    await expect(files).toContainText(['scan.pdf', 'PDF 1']);
    await expect(page.getByText('Uploading…')).toHaveCount(0);
    await page.getByRole('button', { name: 'Save' }).click();
    await expect(files.first()).toContainText('This file was not uploaded. Remove it or choose it again.');
    await expect(page).toHaveURL(/\/expenses\/new$/);
    // the same name again: the new try takes the place of the failed one
    await page.getByLabel('Bill files').setInputFiles([{ ...bad, buffer: PDF }]);
    await expect(files).toContainText(['PDF 1', 'PDF 2']);
    await expect(page.getByText('scan.pdf')).toHaveCount(0);
    await page.getByRole('button', { name: 'Remove PDF 2' }).click();
    await page.getByRole('button', { name: 'Remove PDF 1' }).click();
    await expect(files).toHaveCount(0);
  });
  await page.getByLabel('Bill files').setInputFiles([
    { name: 'IMG_1.jpg', mimeType: 'image/jpeg', buffer: turned },
    { name: 'Ramesh salary Dec.pdf', mimeType: 'application/pdf', buffer: PDF },
    { name: 'IMG_2.jpg', mimeType: 'image/jpeg', buffer: large },
    { name: 'bill.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('<html></html>') },
  ]);
  await expect(page.getByText('Only JPEG, PNG or PDF files are accepted.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Save' })).toBeEnabled({ timeout: 30_000 });
  // F-008 AC-1.13, 1.14 (B-058): nothing is saved while the refused file is in the list
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('This file was not uploaded. Remove it or choose it again.')).toHaveCount(1);
  await page.getByRole('button', { name: 'Remove bill.jpg' }).click();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Recorded');
  const first = page.url();

  // the photo is upright, shows no place any more, and the large one was made smaller before it was sent
  const small = page.getByRole('img', { name: 'Picture 1' });
  await expect(small).toBeVisible({ timeout: 20_000 });
  const seen = await small.evaluate((i: HTMLImageElement) => {
    const c = document.createElement('canvas');
    c.width = i.naturalWidth;
    c.height = i.naturalHeight;
    const x = c.getContext('2d')!;
    x.drawImage(i, 0, 0);
    return {
      width: i.naturalWidth,
      height: i.naturalHeight,
      top: x.getImageData(150, 40, 1, 1).data[0]!,
      bottom: x.getImageData(150, 360, 1, 1).data[0]!,
      src: i.src,
    };
  });
  expect(seen).toMatchObject({ width: 300, height: 400 });
  expect(seen.top).toBeLessThan(60);
  expect(seen.bottom).toBeGreaterThan(200);
  expect(seen.src).toMatch(/^data:image\/jpeg;base64,/);
  expect(Buffer.from(seen.src.split(',')[1]!, 'base64').includes('Exif')).toBe(false);
  const size = await page
    .getByRole('img', { name: 'Picture 3' })
    .evaluate((i: HTMLImageElement) => [i.naturalWidth, i.naturalHeight]);
  expect(size).toEqual([2000, 1500]);
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download PDF 2' }).click(),
  ]);
  expect(download.suggestedFilename()).toMatch(/^expense-\d{4}-\d{2}-\d{2}-2\.pdf$/);
  expect(
    readFileSync(await download.path())
      .subarray(0, 5)
      .toString(),
  ).toBe('%PDF-');

  // change, hostile text, and the summary whose row opens the list with the same figure
  await fill(page, 'WATER', 'Jal <b>Tankers</b>', '400');
  await page.getByLabel('Description (optional)').fill('<script>alert(1)</script>');
  await page.getByRole('button', { name: 'Save' }).click();
  await page.getByRole('link', { name: 'Change' }).click();
  await page.getByLabel('Amount (₹)').fill('499.50');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-amount')).toHaveText('₹499.50');
  await expect(page.getByTestId('expense-title')).toHaveText('Jal <b>Tankers</b>');
  await expect(page.getByTestId('expense-description')).toHaveText('<script>alert(1)</script>');
  await expect(page.getByTestId('expense-changed')).toContainText('Asha Patil');
  const second = page.url();
  await page.goto('/expenses');
  await expect(page.getByTestId('expenses-summary')).toHaveText('2 expenses · counted total ₹13,000.00');
  await page.goto('/expenses/summary');
  await expect(page.getByTestId('summary-total')).toContainText('₹13,000.00');
  await page.getByRole('link', { name: 'Show the expenses of Repairs and maintenance' }).click();
  await expect(page.getByTestId('expenses-summary')).toHaveText('1 expense · counted total ₹12,500.50');

  // cancel: it leaves the total and stays in the list
  await page.goto(second);
  await page.getByRole('button', { name: 'Cancel expense' }).click();
  await page.getByRole('alertdialog').getByRole('textbox').fill('typed twice');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel expense' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Cancelled');
  await page.goto('/expenses');
  await expect(page.getByTestId('expenses-summary')).toHaveText('2 expenses · counted total ₹12,500.50');

  // approval on: what is recorded stays counted, a new one waits and the Sender cannot decide
  await page.goto('/expenses/settings');
  await page.getByLabel('Expenses need approval by a second person').check();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('The setting is saved.')).toBeVisible();
  const enterWaiting = async (vendor: string, amount: string) => {
    await fill(page, 'LIFT', vendor, amount);
    await expect(page.getByTestId('will-wait')).toBeVisible();
    await page.getByRole('button', { name: 'Save' }).click();
    await expect(page.getByTestId('waiting-for')).toHaveText('Waiting for another Admin or Treasurer');
    await expect(page.getByRole('button', { name: 'Approve' })).toHaveCount(0);
    return page.url();
  };
  const third = await enterWaiting('Otis Lifts', '8000');
  const fourth = await enterWaiting('Kone Lifts', '9000');
  await page.goto('/expenses');
  await expect(page.getByTestId('expenses-summary')).toHaveText('4 expenses · counted total ₹12,500.50');
  await expect(page.getByTestId('waiting-for-me')).toHaveCount(0);

  // the second person: from the Inbox to the expense, approves; from the line above the list to the other one, rejects
  const meera = await logIn(browser, request, MEERA);
  watchHosts(meera);
  meera.setDefaultTimeout(30_000);
  const inbox = meera.getByRole('link', { name: /^Open notification: Expense waiting for approval/ });
  await expect(async () => {
    await meera.goto('/notifications');
    await expect(inbox).toHaveCount(2, { timeout: 3_000 });
  }).toPass({ timeout: 60_000 });
  await inbox.last().click();
  await expect(meera.getByTestId('inbox-item-body')).toHaveText(
    'Expense waiting for approval: Otis Lifts, ₹8,000.00, Lift',
  );
  await meera.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(meera.getByTestId('expense-title')).toHaveText('Otis Lifts');
  await meera.getByRole('button', { name: 'Approve' }).click();
  await meera.getByRole('alertdialog').getByRole('button', { name: 'Approve' }).click();
  await expect(meera.getByTestId('expense-status')).toHaveText('Approved');
  await expect(meera.getByTestId('expense-approved')).toContainText('Meera Joshi');
  await meera.goto('/expenses?category=WATER');
  await expect(meera.getByTestId('waiting-for-me')).toHaveText('1 expense waits for your approval');
  for (const lang of ['en', 'hi', 'mr']) {
    await setLanguage(meera, MEERA.mobile, lang);
    await meera.goto('/expenses?month=all&status=WAITING_APPROVAL');
    await expect(meera.getByTestId('waiting-for-me')).toBeVisible();
    await checkScreen(meera, `f007-list-waiting-${lang}`, RAW);
    await meera.goto(fourth);
    await expect(meera.getByTestId('expense-title')).toBeVisible();
    await checkScreen(meera, `f007-details-decide-${lang}`, RAW);
    await meera.goto('/expenses/settings');
    await expect(meera.getByTestId('approvers')).toBeVisible();
    await checkScreen(meera, `f007-settings-read-only-${lang}`, RAW);
  }
  await setLanguage(meera, MEERA.mobile, 'en');
  await meera.goto('/expenses');
  await meera.getByTestId('waiting-for-me').click();
  await meera.getByRole('link', { name: /Kone Lifts$/ }).click();
  await meera.getByRole('button', { name: 'Reject' }).click();
  const dialog = meera.getByRole('alertdialog');
  await dialog.getByRole('textbox').fill('  x    ');
  await dialog.getByRole('button', { name: 'Reject' }).click();
  await expect(dialog.getByText('This text is too long or too short')).toBeVisible();
  await dialog.getByRole('textbox').fill('no bill attached');
  await checkScreen(meera, 'f007-reject-dialog-en', RAW);
  await dialog.getByRole('button', { name: 'Reject' }).click();
  await expect(meera.getByTestId('expense-status')).toHaveText('Rejected');
  await meera.context().close();

  // the Sender is told, reads the reason on the expense, corrects it and sends it again
  await expect(async () => {
    await page.goto('/notifications');
    await expect(page.getByRole('link', { name: 'Open notification: Expense rejected' })).toHaveCount(1, {
      timeout: 3_000,
    });
  }).toPass({ timeout: 60_000 });
  await expect(page.getByRole('link', { name: 'Open notification: Expense approved' })).toHaveCount(1);
  await page.getByRole('link', { name: 'Open notification: Expense rejected' }).click();
  await expect(page.getByTestId('inbox-item-body')).toContainText('Expense rejected: Kone Lifts, ₹9,000.00.');
  await expect(page.getByTestId('inbox-item-body')).not.toContainText('no bill attached');
  await page.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(page.getByTestId('expense-rejectReason')).toHaveText('no bill attached');
  await page.getByRole('link', { name: 'Change' }).click();
  await expect(page.getByTestId('will-wait')).toBeVisible();
  await page.getByLabel('Amount (₹)').fill('9100');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Waiting for approval');
  await page.goto('/expenses');
  await expect(page.getByTestId('expenses-summary')).toHaveText('4 expenses · counted total ₹20,500.50');

  // every screen in three languages at both widths
  for (const lang of ['en', 'hi', 'mr']) {
    await setLanguage(page, ASHA, lang);
    for (const [name, url, ready] of [
      ['list', '/expenses', 'expenses-summary'],
      ['details-files', first, 'expense-title'],
      ['details-cancelled', second, 'expense-title'],
      ['details-approved', third, 'expense-title'],
      ['details-sender', fourth, 'waiting-for'],
      ['summary', '/expenses/summary', 'summary-total'],
      ['settings', '/expenses/settings', 'approvers'],
      ['form', '/expenses/new', 'will-wait'],
    ] as const) {
      await page.goto(url);
      await expect(page.getByTestId(ready)).toBeVisible();
      if (name === 'details-files')
        await expect(page.locator('img[src^="data:image/jpeg"]')).toHaveCount(2, { timeout: 20_000 });
      if (name === 'form') await page.locator('button[type=submit]').click();
      await checkScreen(page, `f007-${name}-${lang}`, RAW);
    }
  }
  await setLanguage(page, ASHA, 'en');
  expect([...hosts].sort()).toEqual([new URL(WEB).origin, new URL(API).origin].sort());
});
