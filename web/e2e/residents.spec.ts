import {
  emailOf,
  expect,
  fitsTheWidth,
  inEveryLanguage,
  logInAsAdmin,
  logInWithCode,
  RESIDENT,
  SCREENSHOTS_F003,
  shot,
  test,
  text,
} from './support';
import { sql } from './db';

/**
 * F-003 slice B, web: link the people of F-002 to flats (S-16), the households of a flat (S-13), the forms (S-14, S-15), the
 * people screens without the flat text, and the resident's own flat (S-18). Starts from an empty structure and leaves it empty;
 * the resident Ravi Kulkarni (legacy flat text B-101) is put back as an F-002 person.
 */
const reset = () =>
  sql(`
    DELETE FROM inbox_item; DELETE FROM notification_request; DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile IN ('+919000000501', '+919000000502', '+919000000503'));
    DELETE FROM known_device; DELETE FROM person WHERE mobile IN ('+919000000501', '+919000000502', '+919000000503');
    UPDATE society_member SET roles_follow_links = false, status = 'ACTIVE', roles = ARRAY['OWNER']::varchar[] WHERE id = '22222222-2222-4222-8222-222222222102';
    UPDATE society_member SET roles_follow_links = false WHERE flat_label IS NOT NULL;
  `);
test.beforeAll(() => {
  reset();
  sql('delete from login_code; delete from login_failure');
});
test.afterAll(reset);

test('S-13 to S-18: link residents, households, forms, my flat', async ({ page, request }) => {
  test.setTimeout(240_000);
  await logInAsAdmin(page, request);

  // a wing and two flats, B-101 matches the old text of the resident
  await page.goto('/wings');
  await page.getByRole('button', { name: 'Add wing' }).click();
  await page.getByLabel('Wing code').fill('B');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('cell', { name: 'B', exact: true })).toBeVisible();
  for (const number of ['101', '102']) {
    await page.goto('/flats/new');
    await page.getByLabel('Wing').selectOption({ label: 'B' });
    await page.getByLabel('Flat number').fill(number);
    await page.getByLabel('Floor').fill('1');
    await page.getByLabel('Area (sq.ft)').fill('900');
    await page.getByRole('button', { name: 'Save flat' }).click();
    await expect(page.getByTestId('flat-label')).toHaveText(`Flat B-${number}`);
  }

  // S-16: link residents
  await page.goto('/flats/link-residents');
  await expect(page.getByTestId('proposal-22222222-2222-4222-8222-222222222102')).toContainText('B-101');
  await shot(page, 'S-16-link-residents', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Confirm Ravi Kulkarni' }).click();
  await expect(page.getByText('1 linked.')).toBeVisible();
  await shot(page, 'S-16-link-residents-done', SCREENSHOTS_F003);

  // S-13: the flat now shows the owner household
  await page.goto('/flats');
  await page.getByRole('link', { name: 'Open flat B-101' }).click();
  await expect(page.getByTestId('owner-household')).toContainText('Ravi Kulkarni');
  await shot(page, 'S-13-flat-households', SCREENSHOTS_F003);
  const flatUrl = page.url();

  // S-14: add tenants (a new person), then see both households
  await page.getByRole('link', { name: 'Add tenants' }).click();
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(
    page.getByText('Choose a person from the list, or enter a name, a mobile number and an e-mail address'),
  ).toBeVisible();
  await shot(page, 'S-14-tenancy-form-errors', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Add a new person' }).click();
  await page.locator('#tenant-person-name').fill('Nisha Iyer');
  await page.locator('#tenant-person-mobile').fill('90000 00501');
  await page.locator('#tenant-person-email').fill(emailOf('90000 00501'));
  await page.getByLabel('Move-in date').fill('2026-01-15');
  await page.getByLabel('Agreement start').fill('2026-01-15');
  await page.getByLabel('Agreement end').fill('2026-12-01');
  await page.getByLabel('Police verification').selectOption('DONE');
  await page.getByLabel('Verified on').fill('2026-01-20');
  await shot(page, 'S-14-tenancy-form', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('tenant-household')).toContainText('Nisha Iyer');
  await expect(page.getByTestId('tenancy-facts')).toContainText('Agreement expired');
  await shot(page, 'S-13-flat-tenant', SCREENSHOTS_F003);

  // a family member in the owner household
  await page.getByTestId('owner-household').getByRole('link', { name: 'Add family member' }).click();
  // F-025 AC-6.2: without an address nothing is saved, in the three languages
  await inEveryLanguage(page, '9000000101', 'S-14-no-address', async (code) => {
    await page.getByRole('button', { name: text(code, 'households.picker.useNew') }).click();
    await page.locator('#family-person-name').fill('Kabir Kulkarni');
    await page.locator('#family-person-mobile').fill('90000 00502');
    await page.locator('form button[type=submit]').click();
    await expect(page.locator('#family-person-email-error')).toContainText(text(code, 'validation.required'));
  });
  await page.getByRole('button', { name: 'Add a new person' }).click();
  await page.locator('#family-person-name').fill('Kabir Kulkarni');
  await page.locator('#family-person-mobile').fill('90000 00502');
  await page.locator('#family-person-email').fill(emailOf('90000 00502'));
  await page.getByLabel('Relation').selectOption('SON');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('Kabir Kulkarni is invited')).toBeVisible();
  await shot(page, 'S-14-family-invited', SCREENSHOTS_F003);
  await page.goto(flatUrl);
  await expect(page.getByTestId('owner-household')).toContainText('Kabir Kulkarni');

  // S-15: transfer shows who loses access before anything is saved
  await page.getByRole('link', { name: 'Transfer flat' }).click();
  await page.getByLabel('Date of transfer').fill('2026-12-10');
  await page.getByRole('button', { name: 'Add a new person' }).click();
  await page.locator('#new-owner-0-name').fill('Meera Joshi');
  await page.locator('#new-owner-0-mobile').fill('90000 00503');
  await page.locator('#new-owner-0-email').fill(emailOf('90000 00503'));
  await expect(page.getByTestId('access-loss')).toContainText('Ravi Kulkarni');
  await shot(page, 'S-15-transfer', SCREENSHOTS_F003);
  await page.goto(flatUrl);

  // the tenants move out: the history shows them
  await page.getByRole('link', { name: 'Tenants move out' }).click();
  await page.getByLabel('Move-out date').fill('2026-12-10');
  await expect(page.getByTestId('access-loss')).toContainText('Nisha Iyer');
  await shot(page, 'S-15-move-out', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Confirm' }).click();
  await expect(page.getByTestId('flat-history')).toContainText('Nisha Iyer');
  await shot(page, 'S-13-flat-history', SCREENSHOTS_F003);

  // the lists: flats with owner and occupancy, people with their flat, the invite without a flat field
  await page.goto('/flats');
  await expect(page.getByRole('link', { name: 'Open flat B-101' })).toBeVisible();
  await shot(page, 'S-12-flats-residents', SCREENSHOTS_F003);
  await page.goto('/people');
  await expect(page.getByText('B-101').first()).toBeVisible();
  await shot(page, 'S-5-people-flats', SCREENSHOTS_F003);
  await page.goto('/people/invite');
  await expect(page.getByTestId('residents-on-flat')).toBeVisible();
  await expect(page.getByLabel('Owner', { exact: true })).toHaveCount(0);
  await shot(page, 'S-6-invite-committee-only', SCREENSHOTS_F003);
  expect(await fitsTheWidth(page)).toBe(true);

  // S-18: the resident sees his flat and may add a family member
  await page.context().clearCookies();
  await page.goto('/login');
  await logInWithCode(page, request, RESIDENT);
  await expect(page.getByTestId('greeting')).toBeVisible();
  await page.getByRole('link', { name: 'My flat' }).first().click();
  await expect(page.getByTestId('my-flat-B-101')).toContainText('Kabir Kulkarni');
  await shot(page, 'S-18-my-flat', SCREENSHOTS_F003);
  await page.getByRole('button', { name: 'Add family member' }).click();
  await page.getByRole('button', { name: 'Add', exact: true }).click();
  await expect(page.getByText('This field is required').first()).toBeVisible();
  await shot(page, 'S-18-my-flat-form-errors', SCREENSHOTS_F003);
  expect(await fitsTheWidth(page)).toBe(true);
  // F-025 AC-6.3: the address is required here too
  await inEveryLanguage(page, RESIDENT.mobile, 'S-18-no-address', async (code) => {
    await page.getByRole('button', { name: text(code, 'myFlat.addFamily') }).click();
    await page.locator('form button[type=submit]').click();
    await expect(page.locator('input[type=email]')).toHaveAttribute('aria-invalid', 'true');
  });
});
