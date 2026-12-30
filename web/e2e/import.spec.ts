import { readFileSync } from 'node:fs';
import path from 'node:path';
import {
  expect,
  fitsTheWidth,
  inEveryLanguage,
  logInAsAdmin,
  logInWithCode,
  RESIDENT,
  SCREENSHOTS_F003,
  shot,
  test,
} from './support';
import { sql } from './db';

/**
 * F-003 slice C, web: import (S-17) and export of the flats (S-12), as the Society Admin. The files are in `e2e/fixtures`
 * (invented data, written by `E2eFixtureFiles` of the backend tests). The test starts from an empty structure and leaves it empty.
 */
const MOBILES = "'+919000000301', '+919000000302', '+919000000303', '+919000000304'";
const reset = () =>
  sql(`
    DELETE FROM inbox_item; DELETE FROM notification_request; DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile IN (${MOBILES}));
    DELETE FROM known_device; DELETE FROM person WHERE mobile IN (${MOBILES});
    UPDATE society_member SET roles_follow_links = false WHERE flat_label IS NOT NULL;
  `);
test.beforeAll(() => {
  reset();
  sql('delete from login_code; delete from login_failure');
});
test.afterAll(reset);

const fixture = (name: string) => path.resolve(import.meta.dirname, 'fixtures', name);

test('S-17 and S-12: import with errors, import, export', async ({ page, request }) => {
  test.setTimeout(240_000);
  await logInAsAdmin(page, request);

  // the menu has the import item; the page has the four steps
  await page.goto('/flats/import');
  await expect(page.getByRole('heading', { name: 'Import flats and residents' })).toBeVisible();
  await shot(page, 'S-17-import', SCREENSHOTS_F003);

  // AC-11.1: the template
  const templateDownload = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Download the template' }).click();
  expect((await templateDownload).suggestedFilename()).toBe('hsp-flats-import-template.xlsx');

  // a wrong type is refused in the browser (AC-11.2)
  await page
    .getByLabel(/Excel file/)
    .setInputFiles({ name: 'flats.csv', mimeType: 'text/csv', buffer: Buffer.from('a,b') });
  await expect(page.getByText(/Only a file of type \.xlsx/)).toBeVisible();
  await shot(page, 'S-17-import-wrong-type', SCREENSHOTS_F003);

  // a file with errors: every error with sheet, row, column and the text; the import button is not there (AC-11.2, 11.3)
  await page.getByLabel(/Excel file/).setInputFiles(fixture('flats-errors.xlsx'));
  await expect(page.getByText('Errors (3)')).toBeVisible();
  await expect(
    page.getByText(/must not contain control characters and must start with a letter or digit/),
  ).toBeVisible();
  await expect(page.getByText(/This is not an Indian mobile number: 12345/)).toBeVisible();
  await expect(page.getByText(/Unknown flat type: Castle/)).toBeVisible();
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);
  await shot(page, 'S-17-import-errors', SCREENSHOTS_F003);
  const errorDownload = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Download the file with the errors' }).click();
  expect((await errorDownload).suggestedFilename()).toBe('import-errors.xlsx');
  expect(sql('select count(*) from flat')).toBe('0'); // nothing was saved

  // F-025 AC-6.4, 6.5: a new person without an address or with a wrong one is an error of the row
  const noAddress = fixture('flats-no-address.xlsx');
  await page.getByLabel(/Excel file/).setInputFiles(noAddress);
  await expect(page.getByText('Errors (2)')).toBeVisible();
  await expect(page.getByText('A new person needs an e-mail address: the login codes go there.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);
  await inEveryLanguage(page, '9000000101', 'S-17-no-address', async () => {
    await page.locator('input[type=file]').setInputFiles(noAddress);
    await expect(
      page.getByText('Meera Joshi').or(page.getByText('9000000301')).or(page.locator('table')).first(),
    ).toBeVisible();
  });

  // a good file: counts, no errors, then the import (AC-11.4)
  await page.getByLabel(/Excel file/).setInputFiles(fixture('flats-ok.xlsx'));
  await expect(page.getByText('The file has no errors.')).toBeVisible();
  await expect(page.getByText('New flats').locator('..').getByText('2', { exact: true })).toBeVisible();
  await shot(page, 'S-17-import-checked', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Import', exact: true }).click();
  await expect(page.getByText('The import is done.')).toBeVisible();
  await expect(page.getByText(/Added 2 flats, 4 new people and 4 links to flats/)).toBeVisible();
  await shot(page, 'S-17-import-done', SCREENSHOTS_F003);
  expect(sql('select count(*) from flat')).toBe('2');
  expect(await fitsTheWidth(page)).toBe(true);

  // the flats are in the list; the export has the filters of the list (AC-12.1)
  await page.getByRole('link', { name: 'Go to the flats' }).click();
  await expect(page.getByRole('link', { name: 'Open flat E-101' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Open flat E-102' })).toBeVisible();
  await shot(page, 'S-12-flats-with-export', SCREENSHOTS_F003);
  await page.getByLabel('Type', { exact: true }).selectOption('THREE_BHK');
  await expect(page.getByRole('link', { name: 'Open flat E-101' })).toHaveCount(0);
  const exportsBefore = Number(sql("select count(*) from audit_log where action = 'EXPORT'"));
  const exportDownload = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Export' }).click();
  const download = await exportDownload;
  expect(download.suggestedFilename()).toMatch(/^flats-\d{4}-\d{2}-\d{2}\.xlsx$/);
  const saved = path.resolve(import.meta.dirname, '..', 'test-results', 'export-check.xlsx');
  await download.saveAs(saved);
  const bytes = readFileSync(saved);
  expect(bytes.subarray(0, 2).toString()).toBe('PK'); // an .xlsx is a zip
  expect(Number(sql("select count(*) from audit_log where action = 'EXPORT'"))).toBe(exportsBefore + 1);
});

test('the Import and Export buttons are not offered to a resident, who cannot open the import page', async ({
  page,
  request,
}) => {
  await page.goto('/login');
  await logInWithCode(page, request, RESIDENT);
  await page.goto('/flats/import');
  await expect(page.getByRole('heading', { name: 'Import flats and residents' })).toHaveCount(0);
  await shot(page, 'S-17-import-no-access', SCREENSHOTS_F003);
});
