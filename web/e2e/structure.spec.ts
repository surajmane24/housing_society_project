import { expect, fitsTheWidth, logInAsAdmin, SCREENSHOTS_F003, shot, test } from './support';
import { sql } from './db';

/**
 * F-003 slice A, web: the society profile (S-10), the wings (S-11), the flats (S-12) and one flat (S-13), driven as the
 * Society Admin. The test starts from an empty structure (no wings, no flats, no address) and leaves it empty again.
 */
const reset = () =>
  sql(`
    DELETE FROM inbox_item; DELETE FROM notification_request; DELETE FROM flat; DELETE FROM wing;
    UPDATE society SET registration_no = NULL, registration_date = NULL, address_line1 = NULL, address_line2 = NULL,
      locality = NULL, city = NULL, state_code = NULL, pin_code = NULL, email = NULL, phone = NULL, pan = NULL,
      gstin = NULL, area_basis = 'CARPET';
  `);
// a login code per hour and number is limited (BR-6): earlier tests of the run have used some
test.beforeAll(() => {
  reset();
  sql('delete from login_code; delete from login_failure');
});
test.afterAll(reset);

test('S-10 to S-13: profile, wings, flats', async ({ page, request }) => {
  test.setTimeout(180_000);
  await logInAsAdmin(page, request);

  // S-10: the profile is not complete, the admin fills it
  await page.goto('/society');
  await expect(page.getByTestId('society-profile-name')).toBeVisible();
  await expect(page.getByText(/The profile is not complete/)).toBeVisible();
  await shot(page, 'S-10-society-incomplete', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Edit profile' }).click();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('This field is required').first()).toBeVisible();
  await page.getByLabel('PIN code').fill('011001');
  await page.getByLabel('Address line 1').fill('12 Lake Road');
  await page.getByLabel('City').fill('Pune');
  await page.getByLabel('State').selectOption('MH');
  await page.getByLabel('PIN code').fill('011001');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(/Enter a 6-digit PIN code/)).toBeVisible();
  await shot(page, 'S-10-society-form-errors', SCREENSHOTS_F003);
  await page.getByLabel('PIN code').fill('411001');
  await page.getByLabel('Area is measured as').selectOption('SUPER_BUILT_UP');
  await page.getByLabel('PAN').fill('abcde1234f');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('The society profile is saved.')).toBeVisible();
  await expect(page.getByText('12 Lake Road, Pune, Maharashtra, 411001')).toBeVisible();
  await expect(page.getByText('ABCDE1234F')).toBeVisible();
  await expect(page.getByText(/The profile is not complete/)).toHaveCount(0);
  await shot(page, 'S-10-society', SCREENSHOTS_F003);

  // S-11: wings
  await page.goto('/wings');
  await expect(page.getByText('No wings yet.')).toBeVisible();
  await shot(page, 'S-11-wings-empty', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Add wing' }).click();
  await page.getByLabel('Wing code').fill('A B');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(/Use 1 to 10 letters or digits, no spaces/)).toBeVisible();
  await page.getByLabel('Wing code').fill('A');
  await page.getByLabel('Wing name (optional)').fill('North wing');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('cell', { name: 'North wing' })).toBeVisible();
  await page.getByRole('button', { name: 'Add wing' }).click();
  await page.getByLabel('Wing code').fill('a');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('This value is already used')).toBeVisible();
  await shot(page, 'S-11-wings-duplicate', SCREENSHOTS_F003);
  await page.getByLabel('Wing code').fill('B');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('cell', { name: 'B', exact: true })).toBeVisible();
  await shot(page, 'S-11-wings', SCREENSHOTS_F003);

  // S-12: flats
  await page.goto('/flats');
  await expect(page.getByText('No flats yet.')).toBeVisible();
  await shot(page, 'S-12-flats-empty', SCREENSHOTS_F003);
  await page.getByRole('link', { name: 'Add flat' }).click();
  await expect(page.getByRole('heading', { name: 'Add flat' })).toBeVisible();
  await page.getByLabel('Wing').selectOption({ label: 'A – North wing' });
  await page.getByLabel('Flat number').fill('A 302');
  await page.getByLabel('Floor').fill('3');
  await page.getByLabel('Area (sq.ft)').fill('850.255');
  await page.getByRole('button', { name: 'Save flat' }).click();
  await expect(page.getByText(/Use 1 to 10 letters or digits, with/)).toBeVisible();
  await expect(page.getByText(/Enter the area in square feet/).first()).toBeVisible();
  await shot(page, 'S-12-flat-form-errors', SCREENSHOTS_F003);
  await page.getByLabel('Flat number').fill('302');
  await page.getByLabel('Area (sq.ft)').fill('850.5');
  await page.getByRole('button', { name: 'Save flat' }).click();

  // S-13: the flat
  await expect(page.getByTestId('flat-label')).toHaveText('Flat A-302');
  await expect(page.getByTestId('flat-area')).toHaveText('850.50 sq.ft');
  await expect(page.getByText('Super built-up area')).toBeVisible();
  await shot(page, 'S-13-flat', SCREENSHOTS_F003);

  // a second flat in the same wing with the same number (other case) is refused at the number
  await page.goto('/flats/new');
  await page.getByLabel('Wing').selectOption({ label: 'A – North wing' });
  await page.getByLabel('Flat number').fill('302');
  await page.getByLabel('Floor').fill('3');
  await page.getByLabel('Area (sq.ft)').fill('900');
  await page.getByRole('button', { name: 'Save flat' }).click();
  await expect(page.getByText('This value is already used')).toBeVisible();
  await page.getByLabel('Flat number').fill('S1');
  await page.getByLabel('Type').selectOption('SHOP');
  await expect(page.getByLabel('Use')).toHaveValue('COMMERCIAL');
  await page.getByRole('button', { name: 'Save flat' }).click();
  await expect(page.getByTestId('flat-label')).toHaveText('Flat A-S1');

  // the list: search, filter, sort
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat A-302' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Open flat A-S1' })).toBeVisible();
  await shot(page, 'S-12-flats', SCREENSHOTS_F003);
  await page.getByLabel('Search by flat').fill('s1');
  await expect(page.getByRole('link', { name: 'Open flat A-302' })).toHaveCount(0);
  await page.getByLabel('Search by flat').fill('');
  await page.getByLabel('Use').selectOption('COMMERCIAL');
  await expect(page.getByRole('link', { name: 'Open flat A-302' })).toHaveCount(0);
  await expect(page.getByRole('link', { name: 'Open flat A-S1' })).toBeVisible();
  await page.getByLabel('Use').selectOption('');
  expect(await fitsTheWidth(page)).toBe(true);

  // a code change of a wing with flats asks first; the labels follow
  await page.goto('/wings');
  await page.getByRole('button', { name: 'Edit A' }).click();
  await page.getByLabel('Wing code').fill('N');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('alertdialog')).toContainText('Flats in this wing: 2');
  await shot(page, 'S-11-wings-relabel', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Change the code' }).click();
  // F-003/BUG-8 (tester): wait until the save has finished; leaving the page at once can cancel the request and the labels stay old
  await expect(page.getByRole('alertdialog')).toHaveCount(0);
  await expect(page.getByRole('cell', { name: 'N', exact: true })).toBeVisible();
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat N-302' })).toBeVisible();

  // change a flat
  await page.getByRole('link', { name: 'Open flat N-302' }).click();
  await page.getByRole('link', { name: 'Edit flat' }).click();
  await expect(page.getByRole('heading', { name: 'Edit flat N-302' })).toBeVisible();
  await expect(page.getByLabel('Flat number')).toHaveValue('302');
  await shot(page, 'S-12-flat-edit', SCREENSHOTS_F003);
  await page.getByLabel('Area (sq.ft)').fill('875');
  await page.getByRole('button', { name: 'Save flat' }).click();
  await expect(page.getByTestId('flat-area')).toHaveText('875.00 sq.ft');

  // delete: a wing that has flats is refused; the flats go first
  await page.goto('/wings');
  await page.getByRole('button', { name: 'Delete N' }).click();
  await page.getByRole('button', { name: 'Delete wing' }).click();
  await expect(page.getByText(/A wing that has flats cannot be deleted/)).toBeVisible();
  for (const label of ['N-302', 'N-S1']) {
    await page.goto('/flats');
    await page.getByRole('link', { name: `Open flat ${label}` }).click();
    await page.getByRole('button', { name: 'Delete flat' }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: 'Delete flat' }).click();
    await expect(page).toHaveURL(/\/flats$/);
  }
  await page.goto('/wings');
  for (const code of ['N', 'B']) {
    await page.getByRole('button', { name: `Delete ${code}`, exact: true }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: 'Delete wing' }).click();
    await expect(page.getByRole('button', { name: `Delete ${code}`, exact: true })).toHaveCount(0);
  }
  await expect(page.getByText('No wings yet.')).toBeVisible();

  // the three pages fit a phone
  await page.setViewportSize({ width: 390, height: 844 });
  for (const path of ['/society', '/wings', '/flats']) {
    await page.goto(path);
    await expect(page.getByRole('heading').first()).toBeVisible();
    expect(await fitsTheWidth(page), path).toBe(true);
  }
});
