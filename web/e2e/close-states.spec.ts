import path from 'node:path';
import { expect, logInAsAdmin, SCREENSHOTS_F003, shot, test } from './support';
import { sql } from './db';

/**
 * F-003 close (T-35): the main error state of the screens that had only the normal state in the screenshots: S-13 (a flat that does
 * not exist), S-15 (the transfer form without its required values) and S-16 (the list cannot be loaded: the server says no).
 * Starts from an empty structure (the two flats come from the import file of `import.spec.ts`) and leaves it empty.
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

test('S-13, S-15, S-16: the main error states', async ({ page, request }) => {
  test.setTimeout(180_000);
  await logInAsAdmin(page, request);

  // load the two flats of the fixture through the import screen
  await page.goto('/flats/import');
  await page.getByLabel(/Excel file/).setInputFiles(path.resolve(import.meta.dirname, 'fixtures', 'flats-ok.xlsx'));
  await expect(page.getByText('The file has no errors.')).toBeVisible();
  await page.getByRole('button', { name: 'Import', exact: true }).click();
  await expect(page.getByText('The import is done.')).toBeVisible();

  // S-13: a flat that does not exist
  await page.goto('/flats/00000000-0000-4000-8000-0000000000ff');
  await expect(page.getByText('This flat does not exist.')).toBeVisible();
  await shot(page, 'S-13-flat-not-found', SCREENSHOTS_F003);

  // S-15: the transfer form refuses an empty date and an empty new owner, and says what is missing
  await page.goto('/flats');
  await page.getByRole('link', { name: 'Open flat E-101' }).click();
  await page.getByRole('link', { name: 'Transfer flat' }).click();
  await page.getByRole('button', { name: 'Add a new person' }).click();
  await page
    .getByRole('button', { name: /^(Confirm|Save)$/ })
    .first()
    .click();
  await expect(page.getByText('This field is required').first()).toBeVisible();
  await shot(page, 'S-15-transfer-errors', SCREENSHOTS_F003);

  // S-16: the list cannot be loaded (the server answers 500 for this call only)
  await page.route('**/api/v1/flat-link-proposals**', (route) =>
    route.fulfill({
      status: 500,
      contentType: 'application/problem+json',
      body: JSON.stringify({ status: 500, code: 'UNKNOWN_ERROR', title: 'x' }),
    }),
  );
  await page.goto('/flats/link-residents');
  await expect(page.getByText('Something went wrong. Please try again.')).toBeVisible();
  await shot(page, 'S-16-link-residents-error', SCREENSHOTS_F003);
});
