import { readFileSync } from 'node:fs';
import path from 'node:path';
import type { Page } from '@playwright/test';
import { clearLoginLimits, sql } from './db';
import {
  checkScreen,
  codeMailedBy,
  emailOf,
  expect,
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
 * F-025, written by the tester: a change of the login address that is interrupted, stopped or tried too often, a login code from before a change, and the
 * mail of a person who reads Hindi while that text is not approved. Invented people of the seed files; the data goes back at the end.
 */
const PERSON = {
  name: 'QA Person 203',
  mobile: '9000000203',
  digits: '919000000203',
  id: '22222222-2222-4222-8222-222222222203',
};
const ADMIN_MOBILE = '9000000101';
const RAW_KEY = /\b(changeEmail|personEmail|loginEmail|profile|people|errors|validation)\.[a-z]\w+/;
const stamp = Date.now().toString(36);
const clearChanges = () =>
  sql(`DELETE FROM action_attempt; DELETE FROM email_confirmation WHERE member_id = '${PERSON.id}'`);
const restore = () => {
  setAddress(PERSON.mobile);
  sql(`UPDATE person SET language = 'en' WHERE mobile IN ('+91${PERSON.mobile}', '+91${ADMIN_MOBILE}')`);
  clearChanges();
};

test.beforeAll(() => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-people.sql'), 'utf8'));
  restore();
  clearLoginLimits();
});
test.afterAll(restore);

const press = (page: Page, key: string) => page.getByRole('button', { name: text('en', key), exact: true }).click();

test('S-62: a reload in the middle keeps the step, a stop starts again, the fourth start of a day is refused (AC-8.7, 8.11, 12.1)', async ({
  browser,
  request,
}) => {
  const current = `keep.${stamp}@example.in`;
  const next = `next.${stamp}@example.in`;
  const page = await logIn(browser, request, PERSON);
  setAddress(PERSON.mobile, current);
  await page.goto('/profile/email');

  const first = await codeMailedBy(request, current, () => press(page, 'changeEmail.start'));
  await page.reload();
  await page.getByLabel(text('en', 'changeEmail.codeCurrent')).fill(first);
  await press(page, 'changeEmail.continue');
  await page.getByLabel(text('en', 'changeEmail.newAddress')).fill(next);
  const second = await codeMailedBy(request, next, () => press(page, 'changeEmail.send'));

  // the page after a reload: still step 2, and the address has to be typed again; a code belongs to one address only
  await page.reload();
  await expect(page.getByTestId('change-email-step')).toHaveText('Step 2 of 2');
  await page.getByLabel(text('en', 'changeEmail.newAddress')).fill(`other.${stamp}@example.in`);
  await page.getByLabel(text('en', 'changeEmail.codeNew')).fill(second);
  await press(page, 'changeEmail.finish');
  await expect(page.getByRole('main').getByRole('alert').first()).toBeVisible();
  expect(sql(`SELECT email FROM person WHERE mobile = '+91${PERSON.mobile}'`)).toBe(current);

  // stopped: the address stays and the way starts at step 1 again
  await press(page, 'changeEmail.cancel');
  await expect(page.getByTestId('profile-email')).toHaveText(current);
  await page.goto('/profile/email');
  await expect(page.getByTestId('change-email-step')).toHaveText('Step 1 of 2');

  // the second and third start go, the fourth of the day says so, and nothing is mailed
  for (let i = 2; i <= 3; i++) {
    await codeMailedBy(request, current, () => press(page, 'changeEmail.start'));
    await press(page, 'changeEmail.cancel');
    await expect(page.getByTestId('profile-email')).toBeVisible();
    await page.goto('/profile/email');
  }
  const mails = (await mailsTo(request, current)).length;
  await press(page, 'changeEmail.start');
  await expect(page.getByText('You started this change too often today.')).toBeVisible();
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, PERSON.mobile, code);
    await page.reload();
    await page.getByRole('button', { name: text(code, 'changeEmail.start') }).click();
    await expect(page.getByRole('main').getByRole('alert').first()).toBeVisible();
    await checkScreen(page, `T-S-62-too-often-${code}`, RAW_KEY);
  }
  expect((await mailsTo(request, current)).length).toBe(mails);
  expect(sql(`SELECT email FROM person WHERE mobile = '+91${PERSON.mobile}'`)).toBe(current);
  await page.context().close();
  restore();
});

test('S-2 and S-7: a login code from before a change by the admin opens nothing, the next one does (AC-9.5, 5.2)', async ({
  page,
  browser,
  request,
}) => {
  const old = `was.${stamp}@example.in`;
  const next = `now.${stamp}@example.in`;
  setAddress(PERSON.mobile, old);
  await logInAsAdmin(page, request); // clears the limits, so before the code below
  const context = await browser.newContext();
  const login = await context.newPage();
  await login.goto('/login');
  await login.getByLabel('Mobile number').fill(PERSON.mobile);
  const code = await codeMailedBy(request, old, () => login.getByRole('button', { name: 'Send code' }).click());

  await page.goto(`/people/${PERSON.id}`);
  await press(page, 'personEmail.change');
  await page.getByLabel(text('en', 'changeEmail.newAddress')).fill(next);
  await page.getByRole('checkbox', { name: text('en', 'personEmail.confirm') }).check();
  await press(page, 'personEmail.save');
  await expect(page.getByTestId('person-email')).toContainText(next);

  await login.getByLabel('Code', { exact: true }).fill(code);
  await login.getByRole('button', { name: 'Log in' }).click();
  await expect(login.getByRole('main').getByRole('alert').first()).toBeVisible();
  await expect(login).toHaveURL(/\/login/);

  clearLoginLimits();
  await login.goto('/login');
  await login.getByLabel('Mobile number').fill(PERSON.mobile);
  const good = await codeMailedBy(request, next, () => login.getByRole('button', { name: 'Send code' }).click());
  await login.getByLabel('Code', { exact: true }).fill(good);
  await login.getByRole('button', { name: 'Log in' }).click();
  await expect(login.getByTestId('greeting')).toBeVisible();
  await context.close();
  restore();
});

test('S-7: the fifty-first action of an hour says why and changes nothing (AC-12.7)', async ({ page, request }) => {
  await logInAsAdmin(page, request);
  sql(`INSERT INTO action_attempt (id, society_id, member_id, action, attempted_at)
       SELECT gen_random_uuid(), m.society_id, m.id, 'PEOPLE_ADMIN', now() - interval '5 minutes'
         FROM society_member m JOIN person p ON p.id = m.person_id, generate_series(1, 50) WHERE p.mobile = '+91${ADMIN_MOBILE}'`);
  await page.goto(`/people/${PERSON.id}`);
  await press(page, 'personEmail.change');
  await page.getByLabel(text('en', 'changeEmail.newAddress')).fill(`never.${stamp}@example.in`);
  await page.getByRole('checkbox', { name: text('en', 'personEmail.confirm') }).check();
  await press(page, 'personEmail.save');
  await expect(page.getByText('You changed too many people in one hour.')).toBeVisible();
  await checkScreen(page, 'T-S-7-too-many', RAW_KEY);
  expect(sql(`SELECT email FROM person WHERE mobile = '+91${PERSON.mobile}'`)).toBe(emailOf(PERSON.mobile));
  clearChanges();
});

test('S-1: a person who reads Hindi gets the code mail in English while the Hindi text is not approved (AC-3.8, 3.2)', async ({
  page,
  request,
}) => {
  clearLoginLimits();
  const address = `hindi.${stamp}@example.in`;
  setAddress(PERSON.mobile, address);
  sql(`UPDATE person SET language = 'hi' WHERE mobile = '+91${PERSON.mobile}'`);
  await page.goto('/login');
  await page.getByLabel('Mobile number').fill(PERSON.mobile);
  await codeMailedBy(request, address, () => page.getByRole('button', { name: 'Send code' }).click());
  const [mail] = await mailsTo(request, address);
  expect(mail!.Subject).toBe('Your HSP login code');
  const body = (await (await request.get(`${MAILPIT}/api/v1/message/${mail!.ID}`)).json()) as {
    Text: string;
    HTML: string;
  };
  expect(body.Text).toContain('10 minutes');
  expect(body.Text + body.HTML).not.toMatch(/[\u0900-\u097f]/);
  expect(body.Text + body.HTML).not.toMatch(/https?:\/\/|<a |<img/i);
  expect(body.Text + body.HTML).not.toContain(PERSON.mobile);
  restore();
});
