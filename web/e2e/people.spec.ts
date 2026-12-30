import { expect, test, ADMIN, emailOf, logInWithCode, shot } from './support';

/**
 * F-002 slice B (T-17): the people screens in the production build, with screenshots at 1280 and 390 px (AC-6.1, 5.1 to
 * 5.5, 6.2 to 6.6, 7.2). One serial test, so the admin logs in once (the login limits of BR-6 apply to the tests too).
 * Invented people: the admin 9000000101 and the six "QA Person 20x" of seed-qa-people.sql.
 */
test('S-5 to S-8: list, search, invite, details, edit, deactivate, number, profile', async ({ page, request }) => {
  // a new number for every run (the invited people stay in the test database)
  const stamp = String(Date.now()).slice(-8);
  const newcomer = { name: `Kavita Rao ${stamp.slice(-4)}`, mobile: `98${stamp}`, flat: 'B-12' };

  await page.goto('/login');
  await logInWithCode(page, request, ADMIN);
  const next = page.getByTestId('greeting').or(page.getByRole('button', { name: 'Continue' }));
  await expect(next).toBeVisible();
  if (await page.getByRole('button', { name: 'Continue' }).isVisible())
    await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page.getByTestId('greeting')).toBeVisible();

  // ---- S-5 the list ----
  await page.getByRole('navigation').getByRole('link', { name: 'People' }).click();
  await expect(page.getByRole('heading', { name: 'People' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  // the number is in its own column and, for phones, a second time under the name (BUG-7): the visible one is checked
  await expect(page.getByText('+91 ******0203').locator('visible=true')).toBeVisible(); // masked, never the full number
  await expect(page.getByText('+919000000203')).toHaveCount(0);
  await shot(page, 'S-5-people-list');

  // search by name (the text is not put into the page address)
  await page.getByLabel('Search by name or mobile number').fill('QA Person 203');
  await expect(page.getByRole('link', { name: 'Open QA Person 204' })).toHaveCount(0);
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  expect(page.url()).not.toContain('QA');
  await shot(page, 'S-5-people-search');

  // nothing found, then the way back
  await page.getByLabel('Search by name or mobile number').fill('nobody here');
  await expect(page.getByText('No person matches these filters.')).toBeVisible();
  await shot(page, 'S-5-people-no-match');
  await page.getByRole('button', { name: 'Clear filters' }).click();
  await expect(page.getByRole('link', { name: 'Open QA Person 204' })).toBeVisible();

  // role and status filters, sorting
  await page.getByLabel('Role', { exact: true }).selectOption('SOCIETY_ADMIN');
  await expect(page.getByRole('link', { name: 'Open Asha Patil' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Open QA Person 204' })).toHaveCount(0);
  await page.getByLabel('Role', { exact: true }).selectOption('');
  await page.getByLabel('Status', { exact: true }).selectOption('ACTIVE');
  await page.getByRole('button', { name: 'Sort by Name' }).click(); // name,desc
  await expect(page.getByRole('row').nth(1)).toContainText('Ravi Kulkarni');
  await shot(page, 'S-5-people-filtered-sorted');
  await page.getByLabel('Status', { exact: true }).selectOption('');

  // ---- S-6 invite ----
  await page.getByRole('link', { name: 'Invite person' }).click();
  await expect(page.getByRole('heading', { name: 'Invite a person' })).toBeVisible();
  await shot(page, 'S-6-invite');
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByText('Choose at least one role')).toBeVisible();
  await shot(page, 'S-6-invite-errors');
  await page.getByLabel('Name').fill(newcomer.name);
  await page.getByLabel('Mobile number').fill('9000000201'); // a QA person: AC-5.4
  await page.getByLabel('E-mail address').fill(emailOf(newcomer.mobile));
  await page.getByRole('checkbox', { name: 'Treasurer' }).check();
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByRole('alert').filter({ hasText: 'already belongs to QA Person 201' })).toBeVisible();
  await shot(page, 'S-6-invite-number-in-use');
  await page.getByLabel('Mobile number').fill(newcomer.mobile);
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByText('Invitation saved')).toBeVisible();
  await expect(page.getByTestId('invite-text')).toContainText('Green Meadows Society');
  await expect(page.getByTestId('invite-text')).toContainText(
    'log in with this mobile number; the code comes to the e-mail address you gave the committee',
  );
  await shot(page, 'S-6-invite-saved');
  await page.getByRole('link', { name: 'Back to the list' }).click();
  await page.getByLabel('Search by name or mobile number').fill(newcomer.name);
  await expect(page.getByRole('row').nth(1)).toContainText('Invited');
  await expect(page.getByRole('row').nth(1)).toContainText('by Asha Patil');
  await shot(page, 'S-5-people-new-invite');

  // ---- S-7 the invited person: details, edit, renew, cancel ----
  await page.getByRole('link', { name: `Open ${newcomer.name}` }).click();
  await expect(page.getByTestId('person-name')).toHaveText(newcomer.name);
  await expect(page.getByTestId('person-mobile')).toHaveText(`+91${newcomer.mobile}`); // the admin may see the full number
  // F-025 AC-9.2: the Society Admin sees the full address and its state
  await expect(page.getByTestId('person-email')).toContainText(emailOf(newcomer.mobile));
  await expect(page.getByTestId('person-email')).toContainText('Not confirmed');
  await shot(page, 'S-7-person-invited');
  await page.getByRole('button', { name: 'Edit', exact: true }).click();
  await expect(page.getByRole('form', { name: 'Edit this person' })).toBeVisible();
  await page.getByLabel('Name').fill(`${newcomer.name} Jr`);
  await page.getByRole('checkbox', { name: 'Treasurer' }).check();
  await shot(page, 'S-7-person-edit');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByTestId('person-name')).toHaveText(`${newcomer.name} Jr`);
  await expect(page.getByText('Treasurer', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Renew invite' }).click();
  await shot(page, 'S-7-renew-confirm');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Renew invite' }).click();
  await expect(page.getByRole('alertdialog')).toHaveCount(0);

  // a new number for the invited person (AC-6.6)
  await page.getByRole('button', { name: 'Change mobile number' }).click();
  await page.getByLabel('Mobile number').fill('12345');
  await page.getByRole('button', { name: 'Change number' }).click();
  await expect(page.getByText(/Enter a valid Indian mobile number/)).toBeVisible();
  await shot(page, 'S-7-change-number-error');
  await page.getByLabel('Mobile number').fill(`97${stamp}`);
  await page.getByRole('button', { name: 'Change number' }).click();
  await expect(page.getByRole('alertdialog')).toBeVisible();
  await shot(page, 'S-7-change-number-confirm');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Change number' }).click();
  await expect(page.getByTestId('person-mobile')).toHaveText(`+9197${stamp}`);

  // ---- S-7 an active person: deactivate, reactivate, new number ----
  await page.goto('/people');
  await page.getByRole('link', { name: 'Open QA Person 206' }).click();
  await page.getByRole('button', { name: 'Deactivate' }).click();
  await shot(page, 'S-7-deactivate-confirm');
  await page.getByRole('alertdialog').getByRole('button', { name: 'Deactivate' }).click();
  await expect(page.getByTestId('person-status')).toHaveText('Deactivated');
  await shot(page, 'S-7-person-deactivated');
  await page.getByRole('button', { name: 'Reactivate' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Reactivate' }).click();
  await expect(page.getByTestId('person-status')).toHaveText('Active');

  // the admin's own entry: no deactivate, no number change, roles locked (AC-6.5)
  await page.goto('/people');
  await page.getByRole('link', { name: 'Open Asha Patil' }).click();
  await expect(page.getByText('This is you')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Deactivate' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Change mobile number' })).toHaveCount(0);
  await shot(page, 'S-7-person-self');

  // cancel the invite of the new person (AC-5.8)
  await page.goto('/people');
  await page.getByLabel('Search by name or mobile number').fill(newcomer.name);
  await page.getByRole('link', { name: `Open ${newcomer.name} Jr` }).click();
  await page.getByRole('button', { name: 'Cancel invite' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel invite' }).click();
  await expect(page).toHaveURL(/\/people$/);

  // ---- S-8 edit the own profile (AC-7.2, 7.5) ----
  await page.goto('/profile');
  await page.getByRole('button', { name: 'Edit profile' }).click();
  await expect(page.locator('form input[type=email]')).toHaveCount(0); // the login address has its own screen (F-025, login-email.spec.ts)
  await page.getByLabel('Name').fill('');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText('This field is required')).toBeVisible();
  await shot(page, 'S-8-profile-edit-error');
  await page.getByLabel('Name').fill(ADMIN.name);
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('button', { name: 'Edit profile' })).toBeVisible();
  await expect(page.getByTestId('profile-name')).toHaveText(ADMIN.name);
  await shot(page, 'S-8-profile-saved');

  // ---- the list when the server fails (the page keeps working and offers "Try again") ----
  await page.route('**/api/v1/people?**', (route) =>
    route.fulfill({
      status: 500,
      contentType: 'application/problem+json',
      body: '{"status":500,"code":"INTERNAL_ERROR"}',
    }),
  );
  await page.goto('/people');
  await expect(page.getByText('The list could not be loaded.')).toBeVisible({ timeout: 15_000 });
  await shot(page, 'S-5-people-error');
  await page.unroute('**/api/v1/people?**');
  await page.getByRole('button', { name: 'Try again' }).click();
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
});
