import type { Page } from '@playwright/test';
import { sql } from './db';
import { API, checkScreen, emailOf, expect, logIn, logInAsAdmin, RESIDENT, shot, test } from './support';

/**
 * F-007, tester: what goes wrong in the real browser. A storage that does not answer, a lost answer, a real server error, a page that is old when
 * "Approve" is pressed, six files, a large noisy photo of a bill, hostile text, and a resident who types the address. Leaves the data as it found it.
 */
const ASHA = '9000000101';
const NILA = { mobile: '9000000721', digits: '919000000721' };
const PERSON = 'f0070000-0000-4000-8000-000000000721';
const MEMBER = 'f0070000-0000-4000-8000-000000000722';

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
    VALUES ('${PERSON}', now(), 'e2e-f007t', now(), 'e2e-f007t', 0, 'Nila Sen', '+91${NILA.mobile}', '${emailOf(NILA.digits)}', 'en');
    INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, status, invited_at,
                                invite_expires_at, activated_at)
    SELECT '${MEMBER}', m.society_id, now(), 'e2e-f007t', now(), 'e2e-f007t', 0, '${PERSON}', ARRAY['TREASURER']::varchar[], 'ACTIVE', now(),
           now() + interval '30 days', now()
    FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ASHA}' LIMIT 1;
  `);
});
test.afterAll(cleanUp);

const pdf = (text: string) => ({
  name: `${text}.pdf`,
  mimeType: 'application/pdf',
  buffer: Buffer.from(`%PDF-1.4\n% ${text}\ntrailer<<>>\n%%EOF\n`),
});
const rows = () => Number(sql('SELECT count(*) FROM expense'));
const UPLOAD = `${API}/api/v1/expense-files`;
const SAVE = `${API}/api/v1/expenses`;
const NOT_UPLOADED = 'This file was not uploaded. Remove it or choose it again.';

async function fill(page: Page, vendor: string, amount: string) {
  await page.goto('/expenses/new');
  await page.getByLabel('Category').selectOption('SECURITY');
  await page.getByLabel('Paid to').fill(vendor);
  await page.getByLabel('Amount (₹)').fill(amount);
}

test('failures while entering an expense: storage down, lost answer, server error, six files, hostile vendor', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000);
  page.setDefaultTimeout(30_000);
  await logInAsAdmin(page, request);

  // a vendor that begins with < or =: refused at the field (BR-16), the other values stay (AC-1.8)
  for (const vendor of ['<script>alert(1)</script>', '=1+1']) {
    await fill(page, vendor, '45000');
    await page.getByRole('button', { name: 'Save' }).click();
    await expect(page.locator('#expense-vendor')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.getByLabel('Paid to')).toHaveValue(vendor);
    await expect(page.getByLabel('Amount (₹)')).toHaveValue('45000');
  }
  await shot(page, 'f007t-vendor-refused');
  expect(rows()).toBe(0);

  // the server fails, then the answer of a save that worked is lost: the same form saves exactly one expense (AC-1.7, 1.8)
  await fill(page, 'Guard Agency', '45000.10');
  await page.getByLabel('Bill files').setInputFiles([pdf('one')]);
  await expect(page.getByRole('button', { name: 'Save' })).toBeEnabled();
  await page.route(
    SAVE,
    (route) => route.fulfill({ status: 500, contentType: 'application/problem+json', body: '{}' }),
    {
      times: 1,
    },
  );
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-failure')).toBeVisible();
  await page.route(
    SAVE,
    async (route) => {
      await route.fetch();
      await route.abort();
    },
    { times: 1 },
  );
  await page.getByRole('button', { name: 'Save' }).click();
  await expect.poll(rows).toBe(1);
  await expect(page.getByTestId('expense-failure')).toBeVisible();
  await expect(page.getByLabel('Paid to')).toHaveValue('Guard Agency');
  await expect(page.getByTestId('upload-items').getByRole('listitem')).toHaveCount(1);
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Recorded');
  await expect(page.getByTestId('file-1')).toBeVisible();
  expect(rows()).toBe(1);

  // a sixth file is refused, the five stay (AC-2.1, 2.2)
  await fill(page, 'Six Files', '1');
  await page.getByLabel('Bill files').setInputFiles(['a', 'b', 'c', 'd', 'e', 'f'].map(pdf));
  await expect(page.getByText('At most 5 files can be attached.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Save' })).toBeEnabled();
  await page.getByRole('button', { name: 'Remove PDF 5' }).click();
  // F-008 AC-1.13 (B-058): the refused sixth file must be taken away first
  const beforeSix = rows();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(NOT_UPLOADED)).toBeVisible();
  expect(rows()).toBe(beforeSix);
  await page.getByRole('button', { name: 'Remove f.pdf' }).click();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('file-4')).toBeVisible();
  await expect(page.getByTestId('file-5')).toHaveCount(0);

  // the storage does not answer (AC-2.12): told at the file, the form keeps its values
  await fill(page, 'Storage Down', '2');
  await page.route(UPLOAD, (route) =>
    route.fulfill({
      status: 503,
      contentType: 'application/problem+json',
      headers: { 'access-control-allow-origin': '*' },
      body: JSON.stringify({ status: 503, code: 'FILE_STORAGE_UNAVAILABLE' }),
    }),
  );
  await page.getByLabel('Bill files').setInputFiles([pdf('lost')]);
  await expect(page.getByText('Files cannot be saved right now. Please try again.')).toBeVisible();
  await expect(page.getByLabel('Paid to')).toHaveValue('Storage Down');
  await shot(page, 'f007t-storage-down');
  // F-007 BUG-2, fixed by B-058 (F-008 AC-1.17): "Save" saves nothing and asks to remove the file or to choose it again
  const before = rows();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(NOT_UPLOADED)).toBeVisible();
  await expect(page).toHaveURL(/\/expenses\/new$/);
  await expect(page.getByLabel('Paid to')).toHaveValue('Storage Down');
  await expect(page.getByLabel('Amount (₹)')).toHaveValue('2');
  expect(rows()).toBe(before);
  await shot(page, 'f008-not-uploaded');

  // the same with the approval On (F-007 AC-2.12): nothing is sent for approval either
  sql(`
    INSERT INTO expense_settings (id, society_id, created_at, created_by, updated_at, updated_by, version, approval_required)
    SELECT gen_random_uuid(), m.society_id, now(), 'e2e', now(), 'e2e', 0, true FROM society_member m WHERE m.id = '${MEMBER}';
  `);
  await fill(page, 'Storage Down Twice', '3');
  await expect(page.getByTestId('will-wait')).toBeVisible();
  await page.getByLabel('Bill files').setInputFiles([pdf('lost')]);
  await expect(page.getByText('Files cannot be saved right now. Please try again.')).toBeVisible();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(NOT_UPLOADED)).toBeVisible();
  expect(rows()).toBe(before);

  // the storage is back: chosen again, the expense is saved with its bill (AC-1.14)
  await page.unroute(UPLOAD);
  await page.getByLabel('Bill files').setInputFiles([pdf('lost')]);
  await expect(page.getByRole('button', { name: 'Remove PDF 1' })).toBeVisible();
  await expect(page.getByText(NOT_UPLOADED)).toHaveCount(0);
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Waiting for approval');
  await expect(page.getByTestId('file-1')).toBeVisible();
  expect(rows()).toBe(before + 1);
  sql('DELETE FROM expense_settings');
});

/** A photo of a bill as a phone makes it: 12 megapixels, noisy, more than 5 MB, with small print. */
async function billPhoto(page: Page): Promise<Buffer> {
  const base64 = await page.evaluate(() => {
    const c = document.createElement('canvas');
    c.width = 3000;
    c.height = 4000;
    const x = c.getContext('2d')!;
    const noise = x.createImageData(3000, 4000);
    for (let i = 0; i < noise.data.length; i += 4) {
      const v = 200 + Math.random() * 55;
      noise.data.set([v, v, v - 10, 255], i);
    }
    x.putImageData(noise, 0, 0);
    x.fillStyle = '#223';
    x.font = '44px serif';
    for (let line = 0; line < 40; line++)
      x.fillText(`${line + 1}. Pump motor rewinding, B wing, HSN 8501, 2 x 1,250.75 = 2,501.50`, 250, 300 + line * 85);
    return c.toDataURL('image/jpeg', 0.97).split(',')[1]!;
  });
  return Buffer.from(base64, 'base64');
}

test('a page that is old when "Approve" is pressed, a large photo of a bill, and people without access', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(300_000);
  page.setDefaultTimeout(30_000);
  await logInAsAdmin(page, request);
  await page.goto('/expenses/settings');
  await page.getByLabel('Expenses need approval by a second person').check();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('The setting is saved.')).toBeVisible();

  const photo = await billPhoto(page);
  expect(photo.length).toBeGreaterThan(5 * 1024 * 1024);
  await fill(page, 'Pump Works', '2501.50');
  await page.getByLabel('Description (optional)').fill('=HYPERLINK("http://x.test") <img src=x onerror=alert(1)>');
  await page.getByLabel('Bill files').setInputFiles([{ name: 'IMG_9.jpg', mimeType: 'image/jpeg', buffer: photo }]);
  await expect(page.getByRole('button', { name: 'Save' })).toBeEnabled({ timeout: 60_000 });
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Waiting for approval');
  const url = page.url();
  const picture = page.getByRole('img', { name: 'Picture 1' });
  await expect(picture).toBeVisible();
  expect(await picture.evaluate((i: HTMLImageElement) => [i.naturalWidth, i.naturalHeight])).toEqual([1500, 2000]);
  await shot(page, 'f007t-bill-photo');

  // the second person reads the question while the Sender changes the amount: what he had not seen is not approved (AC-6.4)
  const nila = await logIn(browser, request, NILA);
  nila.setDefaultTimeout(30_000);
  await nila.goto(url);
  await expect(nila.getByTestId('expense-amount')).toHaveText('₹2,501.50');
  await nila.getByRole('button', { name: 'Approve' }).click();
  await page.getByRole('link', { name: 'Change' }).click();
  await page.getByLabel('Amount (₹)').fill('92501.50');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('expense-amount')).toHaveText('₹92,501.50');
  await nila.getByRole('alertdialog').getByRole('button', { name: 'Approve' }).click();
  await expect(nila.getByTestId('decision-failure')).toHaveText(
    'This expense was changed by someone else. Please open it again.',
  );
  await expect(nila.getByTestId('expense-amount')).toHaveText('₹92,501.50');
  await expect(nila.getByTestId('expense-status')).toHaveText('Waiting for approval');
  await checkScreen(nila, 'f007t-approve-too-late', /\bexpenses\.[a-z]+/);

  // the same for the reason that is being typed when the Sender cancels
  await nila.getByRole('button', { name: 'Reject' }).click();
  await nila.getByRole('alertdialog').getByRole('textbox').fill('The amount is wrong');
  await page.getByRole('button', { name: 'Cancel expense' }).click();
  await page.getByRole('alertdialog').getByRole('textbox').fill('typed twice');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel expense' }).click();
  await expect(page.getByTestId('expense-status')).toHaveText('Cancelled');
  await nila.getByRole('alertdialog').getByRole('button', { name: 'Reject' }).click();
  await expect(nila.getByTestId('decision-failure')).toHaveText('This expense is already cancelled');
  await expect(nila.getByTestId('expense-status')).toHaveText('Cancelled');
  await nila.context().close();

  // a file has no address that works without a login (AC-2.8), and a resident sees no menu item and no page (AC-3.6)
  const file = sql("SELECT owner_id || '/files/' || id FROM stored_file WHERE status = 'ATTACHED'");
  expect((await request.get(`${SAVE}/${file}`)).status()).toBe(401);
  const owner = await logIn(browser, request, RESIDENT);
  await expect(owner.getByRole('link', { name: 'Expenses' })).toHaveCount(0);
  for (const path of [url, '/expenses', '/expenses/new', '/expenses/summary', '/expenses/settings', `${url}/edit`]) {
    await owner.goto(path);
    await expect(owner.getByText('Your roles do not allow this page.')).toBeVisible();
    await expect(owner.locator('body')).not.toContainText('Pump Works');
  }
  await owner.context().close();
});
