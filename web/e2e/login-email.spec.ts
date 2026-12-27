import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { APIRequestContext, Page } from '@playwright/test';
import { clearLoginLimits, sql } from './db';
import {
  checkScreen,
  codeMailedBy,
  emailOf,
  expect,
  inEveryLanguage,
  logIn,
  logInAsAdmin,
  MAILPIT,
  mailsTo,
  setAddress,
  setLanguage,
  test,
  text,
} from './support';

/**
 * F-025 slices C and D: the address where the login codes go. A person without one (from before the address was required), the people list and details for the
 * roles, the invite form, the welcome step, each in en, hi and mr. Invented people of the seed files; the data goes back at the end.
 */
const ADMIN_MOBILE = '9000000101';
const [NEW, WITHOUT] = ['5', '6'].map((n) => ({
  name: `QA Person 20${n}`,
  mobile: `900000020${n}`,
  digits: `91900000020${n}`,
  id: `22222222-2222-4222-8222-22222222220${n}`,
})) as [Person, Person];
interface Person {
  name: string;
  mobile: string;
  digits: string;
  id: string;
}
const TREASURER = { mobile: '9000000301', digits: '919000000301' };
const NOTICE = 'Add your e-mail address. Without it you cannot log in again.';

const withoutAddress = (mobile: string) =>
  sql(`UPDATE person SET email = NULL, email_confirmed_at = NULL, email_exempt = true WHERE mobile = '+91${mobile}'`);
const restore = () => {
  for (const p of [NEW, WITHOUT]) {
    setAddress(p.mobile);
    sql(`UPDATE person SET language = 'en' WHERE mobile = '+91${p.mobile}';
         UPDATE society_member SET status = 'ACTIVE' WHERE id = '${p.id}'`);
  }
  sql(`UPDATE person SET language = 'en' WHERE mobile = '+91${ADMIN_MOBILE}'`);
};
test.beforeAll(() => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-roles.sql'), 'utf8'));
  restore();
  clearLoginLimits();
});
test.afterAll(restore);

const errorOf = (page: Page, code: string, key: string) =>
  expect(page.locator('#email-error')).toContainText(text(code, key));

test('S-4 and S-8: a person without an address gets a notice, and logging out asks first (AC-7.2, 7.3)', async ({
  browser,
  request,
}) => {
  const page = await logIn(browser, request, WITHOUT);
  await expect(page.getByTestId('no-email-notice')).toHaveCount(0);
  withoutAddress(WITHOUT.mobile);
  await page.reload();
  await expect(page.getByTestId('no-email-notice')).toContainText(NOTICE);
  await inEveryLanguage(page, WITHOUT.mobile, 'S-4-no-address', async (code) => {
    await expect(page.getByTestId('no-email-notice')).toContainText(text(code, 'home.noEmail'));
  });
  await page.getByRole('link', { name: 'Change e-mail address' }).click();
  await expect(page).toHaveURL(/\/profile\/email$/);
  // S-62 without an address: there is nothing to prove, the new one is asked at once (AC-8.8)
  await inEveryLanguage(page, WITHOUT.mobile, 'S-62-no-address', async (code) => {
    await expect(page.getByLabel(text(code, 'changeEmail.newAddress'))).toBeVisible();
  });
  await page.goto('/profile');
  await inEveryLanguage(page, WITHOUT.mobile, 'S-8-log-out-no-address', async (code) => {
    await page.getByRole('button', { name: text(code, 'profile.logout'), exact: true }).click();
    await expect(page.getByText(text(code, 'profile.logoutNoEmailText'))).toBeVisible();
  });
  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.getByTestId('profile-name')).toBeVisible(); // still logged in
  await page.context().close();
});

test('S-5, S-6, S-7: state of the addresses, an invite without an address, a shared address (AC-6.1, 7.5, 9.2, 11.7)', async ({
  page,
  browser,
  request,
}) => {
  withoutAddress(WITHOUT.mobile);
  await logInAsAdmin(page, request);
  await page.goto('/people');
  await inEveryLanguage(page, ADMIN_MOBILE, 'S-5-people', async () => {
    await expect(page.getByTestId('cannot-log-in')).toContainText('1');
    await expect(page.getByRole('row').nth(1)).toBeVisible();
  });
  await page.getByRole('button', { name: 'Show them' }).click();
  await expect(page.getByRole('row')).toHaveCount(2); // the head and one person
  await expect(page.getByRole('row').nth(1)).toContainText(WITHOUT.name);
  await expect(page.getByRole('row').nth(1)).toContainText('Missing');

  await page.goto(`/people/${NEW.id}`);
  await inEveryLanguage(page, ADMIN_MOBILE, 'S-7-person-admin', async (code) => {
    await expect(page.getByTestId('person-email')).toContainText(emailOf(NEW.mobile));
    await expect(page.getByTestId('person-email')).toContainText(text(code, 'loginEmail.state.NOT_CONFIRMED'));
  });

  await page.goto('/people/invite');
  await inEveryLanguage(page, ADMIN_MOBILE, 'S-6-no-address', async (code) => {
    await page.getByLabel(text(code, 'people.form.name')).fill('Never Saved');
    await page.locator('#mobile').fill('9000000988');
    await page.getByRole('checkbox').first().check();
    await page.locator('form button[type=submit]').click();
    await errorOf(page, code, 'validation.required');
  });
  // a committee person cannot use the address of somebody else
  await page.locator('#email').fill(emailOf(NEW.mobile).toUpperCase());
  await page.locator('form button[type=submit]').click();
  await errorOf(page, 'en', 'validation.emailCommitteeShared');
  expect(sql(`SELECT count(*) FROM person WHERE mobile = '+919000000988'`)).toBe('0');

  // the Treasurer sees the state, never the address or the number of people without one
  const treasurer = await logIn(browser, request, TREASURER);
  await treasurer.goto('/people');
  await expect(treasurer.getByRole('row').nth(1)).toBeVisible();
  await expect(treasurer.getByTestId('cannot-log-in')).toHaveCount(0);
  await treasurer.goto(`/people/${NEW.id}`);
  await expect(treasurer.getByTestId('person-email')).toHaveText('Not confirmed');
  await treasurer.context().close();
});

test('S-3: the welcome step shows my address and who can log in with it (AC-11.8)', async ({ browser, request }) => {
  const page = await logIn(browser, request, NEW);
  sql(`UPDATE society_member SET status = 'INVITED' WHERE id = '${NEW.id}'`);
  await page.goto('/welcome');
  await inEveryLanguage(page, NEW.mobile, 'S-3-welcome', async (code) => {
    await expect(page.getByTestId('welcome-email')).toContainText(emailOf(NEW.mobile));
    await expect(page.getByTestId('welcome-email')).toContainText(text(code, 'loginEmail.mailboxSelf'));
  });
  await page.context().close();
});

test('S-1 and S-2: a number without an address and an unknown one get the same screen and no mail (AC-4.1, 7.1)', async ({
  page,
  request,
}) => {
  withoutAddress(WITHOUT.mobile);
  const all = async () =>
    ((await (await request.get(`${MAILPIT}/api/v1/messages`, { params: { limit: '1' } })).json()) as { total: number })
      .total;
  const before = await all();
  const seen: string[] = [];
  for (const mobile of [WITHOUT.mobile, '9000000977']) {
    clearLoginLimits();
    await page.goto('/login');
    await page.getByLabel('Mobile number').fill(mobile);
    await page.getByRole('button', { name: 'Send code' }).click();
    await expect(page.getByTestId('code-sent-to')).toBeVisible();
    await expect(page.locator('body')).not.toContainText('@');
    // a wrong code is refused as for everybody
    await page.getByLabel('Code', { exact: true }).fill('123456');
    await page.getByRole('button', { name: 'Log in' }).click();
    await expect(page.getByRole('alert').filter({ hasText: 'Wrong code' })).toContainText('Tries left: 4.');
    seen.push((await page.getByRole('main').innerText()).replace(mobile.slice(-4), 'NNNN').replace(/\d:\d\d/g, 'M:SS'));
  }
  expect(seen[1]).toBe(seen[0]);
  // the next mail of the server is the one of a person with an address, so nothing was on its way before it
  clearLoginLimits();
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(NEW.mobile);
  await codeMailedBy(request, emailOf(NEW.mobile), () => page.getByRole('button', { name: 'Send code' }).click());
  expect(await all()).toBe(before + 1);
  setAddress(WITHOUT.mobile);
});

test('S-1, S-2, S-3, S-5, S-8: what the screens say when something is wrong (AC-15.2)', async ({
  page: login,
  browser,
  request,
}) => {
  test.setTimeout(120_000);
  await login.goto('/login');
  await inEveryLanguage(login, NEW.mobile, 'S-1-error', async (code) => {
    await login.locator('#mobile').fill('12345');
    await login.locator('form button[type=submit]').click();
    await expect(login.locator('#mobile-error')).toContainText(text(code, 'validation.mobile'));
  });
  await inEveryLanguage(login, NEW.mobile, 'S-2-error', async () => {
    clearLoginLimits();
    await login.locator('#mobile').fill(NEW.mobile);
    await login.locator('form button[type=submit]').click();
    await expect(login.getByTestId('code-sent-to')).toBeVisible();
    await login.locator('#code').fill('12');
    await login.locator('form button[type=submit]').click();
    await expect(login.locator('#code-error')).toBeVisible();
  });

  const page = await logIn(browser, request, NEW);
  await page.goto('/profile');
  await inEveryLanguage(page, NEW.mobile, 'S-8-error', async (code) => {
    await page.getByRole('button', { name: text(code, 'profile.edit'), exact: true }).click();
    await page.locator('#profile-edit-name').fill('');
    await page.locator('form button[type=submit]').click();
    await expect(page.locator('#profile-edit-name-error')).toContainText(text(code, 'validation.required'));
  });
  sql(`UPDATE society_member SET status = 'INVITED' WHERE id = '${NEW.id}'`);
  await page.goto('/welcome');
  await inEveryLanguage(page, NEW.mobile, 'S-3-error', async (code) => {
    await page.locator('#name').fill('');
    await page.locator('form button[type=submit]').click();
    await expect(page.locator('#name-error')).toContainText(text(code, 'validation.required'));
  });
  sql(`UPDATE society_member SET status = 'ACTIVE' WHERE id = '${NEW.id}'`);
  await page.context().close();

  const admin = await logIn(browser, request, { mobile: ADMIN_MOBILE, digits: `91${ADMIN_MOBILE}` });
  await admin.route('**/api/v1/people?*', (route) => route.abort());
  await admin.goto('/people');
  await inEveryLanguage(admin, ADMIN_MOBILE, 'S-5-error', async (code) => {
    await expect(admin.getByText(text(code, 'errors.NETWORK_ERROR'))).toBeVisible({ timeout: 20_000 });
  });
  await admin.context().close();
});

const RAW_KEY = /\b(changeEmail|personEmail|loginEmail|profile|people|errors|validation)\.[a-z]\w+/;
const stamp = Date.now().toString(36);
/** The limits of the changes themselves: this file changes the address of one person three times. */
const clearChangeLimits = () =>
  sql(`DELETE FROM action_attempt; DELETE FROM email_confirmation WHERE member_id = '${NEW.id}'`);

/** Asks for a login code on this page and logs in with the code that this mailbox got. */
async function logInFrom(page: Page, request: APIRequestContext, who: Person, address: string) {
  clearLoginLimits();
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(who.mobile);
  const code = await codeMailedBy(request, address, () => page.getByRole('button', { name: 'Send code' }).click());
  await page.getByLabel('Code', { exact: true }).fill(code);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByTestId('greeting')).toBeVisible();
}

test('S-8 and S-62: I change my address with a code from the old and one from the new mailbox (US-8)', async ({
  browser,
  request,
}) => {
  test.setTimeout(120_000);
  clearChangeLimits();
  const page = await logIn(browser, request, NEW);
  const other = await logIn(browser, request, NEW); // another device
  let current = `start.${stamp}@example.in`;
  setAddress(NEW.mobile, current);
  // three changes, one in each language: the last screen exists only once, so it cannot be loaded again in another language
  for (const code of ['hi', 'mr', 'en']) {
    const next = `${code}.${stamp}@example.in`;
    await setLanguage(page, NEW.mobile, code);
    await page.goto('/profile');
    await expect(page.getByTestId('profile-email')).toHaveText(current);
    await checkScreen(page, `S-8-address-${code}`, RAW_KEY);
    await page.getByRole('link', { name: text(code, 'changeEmail.title') }).click();
    await expect(page.getByTestId('lost-mailbox')).toHaveText(text(code, 'changeEmail.lostMailbox'));
    await checkScreen(page, `S-62-start-${code}`, RAW_KEY);

    const first = await codeMailedBy(request, current, () =>
      page.getByRole('button', { name: text(code, 'changeEmail.start') }).click(),
    );
    await page.getByLabel(text(code, 'changeEmail.codeCurrent')).fill(first === '000000' ? '000001' : '000000');
    await page.getByRole('button', { name: text(code, 'changeEmail.continue') }).click();
    await expect(page.getByLabel(text(code, 'changeEmail.codeCurrent'))).toHaveValue('');
    await expect(page.getByRole('alert').filter({ hasText: '4' })).toBeVisible();
    await checkScreen(page, `S-62-current-${code}`, RAW_KEY);
    await page.getByLabel(text(code, 'changeEmail.codeCurrent')).fill(first);
    await page.getByRole('button', { name: text(code, 'changeEmail.continue') }).click();

    await page.getByLabel(text(code, 'changeEmail.newAddress')).fill(next);
    const second = await codeMailedBy(request, next, () =>
      page.getByRole('button', { name: text(code, 'changeEmail.send'), exact: true }).click(),
    );
    await expect(page.getByLabel(text(code, 'changeEmail.codeNew'))).toBeVisible();
    await checkScreen(page, `S-62-new-${code}`, RAW_KEY);
    await page.getByLabel(text(code, 'changeEmail.codeNew')).fill(second);
    await page.getByRole('button', { name: text(code, 'changeEmail.finish') }).click();
    await expect(page.getByTestId('change-email-done')).toContainText(next);
    await checkScreen(page, `S-62-done-${code}`, RAW_KEY);
    current = next;
  }
  // both mailboxes were told, the other device is logged out, this one is not
  for (const address of [`mr.${stamp}@example.in`, `en.${stamp}@example.in`]) {
    await expect.poll(async () => (await mailsTo(request, address)).length).toBeGreaterThanOrEqual(2);
  }
  await other.goto('/profile');
  await expect(other).toHaveURL(/\/login/);
  await page.goto('/profile');
  await expect(page.getByTestId('profile-email')).toHaveText(current);
  await expect(page.getByTestId('email-confirm-status')).toHaveText('Confirmed');
  // the next login code goes to the new mailbox
  await logInFrom(other, request, NEW, current);
  await other.context().close();
  await page.context().close();
  setAddress(NEW.mobile);
});

test('S-7: a Society Admin sets the address of a person, who then logs in with it (US-9)', async ({
  page,
  browser,
  request,
}) => {
  clearChangeLimits();
  const person = await logIn(browser, request, NEW);
  const old = `before.${stamp}@example.in`;
  const next = `admin.${stamp}@example.in`;
  setAddress(NEW.mobile, old);
  await logInAsAdmin(page, request);
  await page.goto(`/people/${NEW.id}`);
  await inEveryLanguage(page, ADMIN_MOBILE, 'S-7-change-address', async (code) => {
    await page.getByRole('button', { name: text(code, 'personEmail.change') }).click();
    await page.getByRole('button', { name: text(code, 'personEmail.save') }).click();
    await expect(page.getByText(text(code, 'personEmail.confirmRequired'))).toBeVisible();
    await expect(page.locator('#person-new-email-error')).toHaveText(text(code, 'validation.required'));
  });
  await page.getByLabel('New e-mail address').fill(next);
  await page.getByRole('checkbox', { name: text('en', 'personEmail.confirm') }).check();
  await page.getByRole('button', { name: 'Change address' }).click();
  await expect(page.getByTestId('person-email-form')).toHaveCount(0);
  await expect(page.getByTestId('person-email')).toContainText(next);
  await expect(page.getByTestId('person-email')).toContainText('Not confirmed');
  for (const address of [old, next]) {
    await expect.poll(async () => (await mailsTo(request, address)).length).toBe(1);
  }
  await person.goto('/profile');
  await expect(person).toHaveURL(/\/login/);
  await logInFrom(person, request, NEW, next);
  await person.context().close();

  // his own address: only the way to his profile (AC-9.7)
  const own = sql(
    `SELECT m.id FROM society_member m JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${ADMIN_MOBILE}'`,
  );
  await page.goto(`/people/${own.trim()}`);
  await inEveryLanguage(page, ADMIN_MOBILE, 'S-7-own', async (code) => {
    await expect(page.getByRole('link', { name: text(code, 'personEmail.ownLink') })).toBeVisible();
    await expect(page.getByRole('button', { name: text(code, 'personEmail.change') })).toHaveCount(0);
  });
  setAddress(NEW.mobile);
});
