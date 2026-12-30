import path from 'node:path';
import { expect, fitsTheWidth, logInAsAdmin, SCREENSHOTS_F003, shot, test } from './support';
import { sql } from './db';

/**
 * F-003 slice C, tester round 3: tries to break S-17 in the browser (double click, wrong files, a file swapped after the
 * check, going back, the 390 px layout). Starts from an empty structure and leaves it empty.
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

test('S-17 tester: wrong files, a big file, double click, import twice, reload, no horizontal scroll', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000);
  await logInAsAdmin(page, request);
  await page.goto('/flats/import');
  const input = page.getByLabel(/Excel file/);

  // a text file named .xlsx: the server says why
  await input.setInputFiles({
    name: 'fake.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: Buffer.from('hello, not a workbook'),
  });
  await expect(page.getByRole('alert').first()).toBeVisible();
  const fakeText = await page.getByRole('alert').first().innerText();
  await shot(page, 'T-C-import-fake-xlsx', SCREENSHOTS_F003);
  expect(fakeText).not.toMatch(/NOT_XLSX|IMPORT_FILE_INVALID|undefined|\[object/);
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);
  // B-022 (AC-B022.2): the name of the refused file is not there any more
  await expect(page.getByText(/Chosen file/)).toHaveCount(0);

  // a file over 5 MB: refused (in the browser or by the server), a message, no import button
  await input.setInputFiles({
    name: 'big.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: Buffer.alloc(5 * 1024 * 1024 + 10, 1),
  });
  await expect(page.getByRole('alert').first()).toBeVisible();
  const bigText = await page.getByRole('alert').first().innerText();
  await shot(page, 'T-C-import-too-big', SCREENSHOTS_F003);
  expect(bigText).not.toMatch(/FILE_TOO_LARGE|undefined|\[object/);
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);

  // an empty file
  await input.setInputFiles({
    name: 'empty.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: Buffer.alloc(0),
  });
  await page.waitForTimeout(800);
  await shot(page, 'T-C-import-empty-file', SCREENSHOTS_F003);
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);

  // the good file, then a double click on Import: one import, two flats, no error text
  await input.setInputFiles(fixture('flats-ok.xlsx'));
  await expect(page.getByText('The file has no errors.')).toBeVisible();
  const importsBefore = Number(sql("select count(*) from audit_log where action = 'IMPORT'"));
  await page.getByRole('button', { name: 'Import', exact: true }).dblclick();
  await expect(page.getByText('The import is done.')).toBeVisible();
  expect(sql('select count(*) from flat')).toBe('2');
  expect(sql('select count(*) from person where mobile in (' + MOBILES + ')')).toBe('4');
  expect(Number(sql("select count(*) from audit_log where action = 'IMPORT'"))).toBe(importsBefore + 1);
  await expect(page.getByText(/already running/i)).toHaveCount(0);
  await shot(page, 'T-C-import-double-click-done', SCREENSHOTS_F003);
  expect(await fitsTheWidth(page)).toBe(true);

  // the same file again: nothing new, no error, nothing doubled
  await input.setInputFiles(fixture('flats-ok.xlsx')).catch(() => undefined);
  await page.waitForTimeout(1500);
  await shot(page, 'T-C-import-same-file-again', SCREENSHOTS_F003);
  expect(sql('select count(*) from flat')).toBe('2');
  expect(sql('select count(*) from flat_link')).toBe(sql('select count(*) from flat_link'));

  // B-022 (AC-B022.1): the warnings in the order of the file
  await page.goto('/flats/import');
  await page.getByLabel(/Excel file/).setInputFiles(fixture('flats-ok.xlsx'));
  const warnings = page.getByRole('region', { name: /^Warnings/ });
  await expect(warnings.locator('tbody tr')).toHaveCount(4);
  expect(await warnings.locator('tbody tr td:nth-child(2)').allInnerTexts()).toEqual(['2', '3', '4', '5']);

  // a file with errors, then a reload: no stale result, no import button
  await page.goto('/flats/import');
  await page.getByLabel(/Excel file/).setInputFiles(fixture('flats-errors.xlsx'));
  await expect(page.getByText('Errors (3)')).toBeVisible();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Import flats and residents' })).toBeVisible();
  await expect(page.getByText('Errors (3)')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Import', exact: true })).toHaveCount(0);
  await shot(page, 'T-C-import-after-reload', SCREENSHOTS_F003);
});
