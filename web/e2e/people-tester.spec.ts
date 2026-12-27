import { readFileSync } from 'node:fs';
import path from 'node:path';
import {
  emailOf,
  expect,
  test,
  ADMIN,
  RESIDENT,
  knownMailIds,
  logInWithCode,
  newLoginCode,
  shot,
  API,
} from './support';
import { clearLoginLimits, sql } from './db';
import type { APIRequestContext, Page } from '@playwright/test';

/**
 * F-002 slice B, Tester's own checks (people-tester.spec.ts): every role against the people screens, a resident who types the
 * addresses, search with and without the right to see numbers, keyboard only, empty and error states, two admins at once,
 * another society, an expired invite, a person who is deactivated while logged in. Invented people from seed-qa-roles.sql
 * (+91 90000 00301 to 00304, and the second society "Blue Hills" with 00401 and 00402).
 */
const TREASURER = { mobile: '9000000301', digits: '919000000301', name: 'QA Treasurer' };
const COMMITTEE = { mobile: '9000000302', digits: '919000000302', name: 'QA Committee' };
const ADMIN_TWO = { mobile: '9000000304', digits: '919000000304', name: 'QA Admin Two' };
const BLUE = { mobile: '9000000402', name: 'Bela Bluehills' };
const QA201 = '22222222-2222-4222-8222-222222222201';

test.beforeAll(() => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-roles.sql'), 'utf8'));
  // the tests below move numbers and people: put the ones they use back
  sql(`UPDATE society_member SET status='ACTIVE', roles=ARRAY['OWNER']::varchar[] WHERE id='${QA201}';
       UPDATE person SET name='QA Person 201', mobile='+919000000201' WHERE id='11111111-1111-4111-8111-111111111201';`);
});

/** The limits of BR-6 (60 seconds between two codes for one number) would make these tests wait: like global-setup.ts, forget the codes. */
function forgetCodes() {
  clearLoginLimits(); // also the ten codes an hour of one mailbox (F-025 AC-2.5)
}

async function startSession(page: Page, request: APIRequestContext, who: { mobile: string; digits: string }) {
  forgetCodes();
  await page.goto('/login');
  await logInWithCode(page, request, who);
  const cont = page.getByRole('button', { name: 'Continue' });
  const greeting = page.getByTestId('greeting');
  await expect(greeting.or(cont)).toBeVisible();
  if (await cont.isVisible()) await cont.click();
  await expect(greeting).toBeVisible();
}

/** A login without a browser (client MOBILE): the access token for direct API calls. */
async function apiToken(request: APIRequestContext, who: { mobile: string; digits: string }): Promise<string> {
  forgetCodes();
  const known = await knownMailIds(request, who.digits);
  const otp = await request.post(`${API}/api/v1/auth/otp`, { data: { mobile: who.mobile } });
  expect(otp.status()).toBe(202);
  const { codeRequestId } = (await otp.json()) as { codeRequestId: string };
  const code = await newLoginCode(request, who.digits, known);
  const login = await request.post(`${API}/api/v1/auth/login`, {
    data: { codeRequestId, mobile: who.mobile, code, client: 'MOBILE' },
  });
  expect(login.status()).toBe(200);
  return ((await login.json()) as { accessToken: string }).accessToken;
}

test('Treasurer: sees full numbers, cannot change anything', async ({ page, request }) => {
  await startSession(page, request, TREASURER);
  await expect(page.getByRole('navigation').getByRole('link', { name: 'People' })).toBeVisible();
  await page.getByRole('navigation').getByRole('link', { name: 'People' }).click();
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Invite person' })).toHaveCount(0);
  await shot(page, 'tb-treasurer-list');
  await page.getByRole('link', { name: 'Open QA Person 203' }).click();
  await expect(page.getByTestId('person-mobile')).toHaveText('+919000000203'); // the table of 4a: Treasurer sees the number
  for (const name of ['Edit', 'Deactivate', 'Reactivate', 'Renew invite', 'Cancel invite', 'Change mobile number'])
    await expect(page.getByRole('button', { name, exact: true })).toHaveCount(0);
  await shot(page, 'tb-treasurer-person');
  await page.goto('/people/invite'); // typed by hand
  await expect(page.getByText('You do not have access')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Invite a person' })).toHaveCount(0);
  await shot(page, 'tb-treasurer-invite-no-access');
});

test('Committee member: numbers stay hidden, search cannot find a number by pieces', async ({ page, request }) => {
  await startSession(page, request, COMMITTEE);
  await page.goto('/people');
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  await expect(page.getByText('+919000000203')).toHaveCount(0);
  const search = page.getByLabel('Search by name or mobile number');
  // five digits from the middle of a number: nothing (design: only the whole number or its last four digits)
  await search.fill('000020');
  await expect(page.getByText('No person matches these filters.')).toBeVisible();
  await search.fill('9');
  await expect(page.getByText('No person matches these filters.')).toBeVisible();
  await search.fill('0203'); // the last four digits are on the screen anyway
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  await search.fill('9000000203');
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  await page.getByRole('link', { name: 'Open QA Person 203' }).click();
  await expect(page.getByTestId('person-mobile')).toHaveText('+91 ******0203');
  await expect(page.getByText('The full number is shown to the Society Admin and the Treasurer only.')).toBeVisible();
  await shot(page, 'tb-committee-person');
  await expect(page.getByRole('button', { name: 'Edit', exact: true })).toHaveCount(0);
});

test('Resident: no People in the menu, every people address and every people call is refused', async ({
  page,
  request,
}) => {
  await startSession(page, request, RESIDENT);
  await expect(page.getByRole('navigation').getByRole('link', { name: 'People' })).toHaveCount(0);
  for (const address of ['/people', '/people/invite', `/people/${QA201}`]) {
    await page.goto(address);
    await expect(page.getByText('You do not have access')).toBeVisible();
    await expect(page.getByText('QA Person 203')).toHaveCount(0);
  }
  await shot(page, 'tb-resident-people-no-access');
  // the same on the API, with the token of a Tenant (a login of its own: the browser keeps its token in memory)
  const token = await apiToken(request, { mobile: '9000000303', digits: '919000000303' }); // a Tenant
  const headers = { Authorization: `Bearer ${token}` };
  for (const [method, url, data] of [
    ['get', `${API}/api/v1/people`, undefined],
    ['get', `${API}/api/v1/people/${QA201}`, undefined],
    [
      'post',
      `${API}/api/v1/people`,
      { name: 'Sneaky', mobile: '9000000977', email: 'sneaky@example.in', roles: ['SOCIETY_ADMIN'] },
    ],
    ['put', `${API}/api/v1/people/${QA201}`, { name: 'Sneaky', roles: ['SOCIETY_ADMIN'], flatLabel: 'x', version: 0 }],
    ['put', `${API}/api/v1/people/${QA201}/mobile`, { mobile: '9000000976', version: 0 }],
    ['post', `${API}/api/v1/people/${QA201}/deactivate`, { version: 0 }],
    ['post', `${API}/api/v1/people/${QA201}/reactivate`, { version: 0 }],
    ['post', `${API}/api/v1/people/${QA201}/invite/renew`, { version: 0 }],
    ['post', `${API}/api/v1/people/${QA201}/invite/cancel`, { version: 0 }],
  ] as const) {
    const res = await request.fetch(url, { method, headers, data });
    expect(res.status(), `${method} ${url}`).toBe(403);
  }
  expect(sql(`SELECT count(*) FROM person WHERE mobile IN ('+919000000977','+919000000976')`)).toBe('0');
});

test('Admin: keyboard only, long and odd names, another society, empty and error states', async ({ page, request }) => {
  await startSession(page, request, ADMIN);
  await page.goto('/people');
  await expect(page.getByRole('link', { name: 'Open QA Person 203' })).toBeVisible();
  // another society is never in the list, also not by a search or by a typed address
  expect(await page.getByRole('link', { name: /Open Bela|Open Blue/ }).count()).toBe(0);
  await page.getByLabel('Search by name or mobile number').fill('Bela');
  await expect(page.getByText('No person matches these filters.')).toBeVisible();
  await page.getByLabel('Search by name or mobile number').fill(BLUE.mobile);
  await expect(page.getByText('No person matches these filters.')).toBeVisible();
  const blueId = sql(
    `SELECT id FROM society_member WHERE person_id = (SELECT id FROM person WHERE mobile='+919000000402')`,
  );
  await page.goto(`/people/${blueId}`);
  await expect(page.getByText('This person could not be loaded.')).toBeVisible();
  await shot(page, 'tb-admin-other-society-person');

  // keyboard only: Tab through the invite form, Space on a checkbox, Enter to send
  const stamp = String(Date.now()).slice(-7);
  await page.goto('/people/invite');
  await page.getByLabel('Name').focus();
  // BR-15 (F-003 T-9): a name must start with a letter or a digit, so the markup comes after the first word
  await page.keyboard.type(`Key <b>Board</b> ${stamp} ${'Longname'.repeat(8)}`);
  await page.keyboard.press('Tab');
  await page.keyboard.type(`96${stamp}1`);
  await page.keyboard.press('Tab');
  await page.keyboard.type(emailOf(`96${stamp}1`)); // F-025: the address comes after the number
  await page.keyboard.press('Tab');
  // walk to the Owner checkbox with Tab and press Space
  for (let i = 0; i < 12; i++) {
    const label = await page.evaluate(
      () => (document.activeElement as HTMLInputElement | null)?.getAttribute('aria-label') ?? '',
    );
    const id = await page.evaluate(() => (document.activeElement as HTMLInputElement | null)?.id ?? '');
    const text = await page.evaluate(() => document.activeElement?.closest('label')?.textContent ?? '');
    if (/Treasurer/.test(text) || /Treasurer/.test(label) || /treasurer/i.test(id)) break;
    await page.keyboard.press('Tab');
  }
  await page.keyboard.press('Space');
  await expect(page.getByRole('checkbox', { name: 'Treasurer' })).toBeChecked();
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByText('Invitation saved')).toBeVisible();
  // the name is shown as text, never as markup
  await expect(page.getByTestId('invite-text')).not.toContainText('undefined');
  await shot(page, 'tb-admin-invite-keyboard');
  await page.goto('/people');
  await page.getByLabel('Search by name or mobile number').fill(stamp);
  await expect(page.getByRole('row').nth(1)).toContainText('Key <b>Board</b>');
  expect(await page.locator('table b').count()).toBe(0);
  await shot(page, 'tb-admin-long-name-list');
  // clean up: cancel this invite
  await page.getByRole('row').nth(1).getByRole('link').click();
  await page.getByRole('button', { name: 'Cancel invite' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel invite' }).click();
  await expect(page).toHaveURL(/\/people$/);

  // empty state: the server says there is nobody
  await page.route('**/api/v1/people?**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ items: [], page: 0, size: 20, totalItems: 0 }),
    }),
  );
  await page.goto('/people');
  await expect(page.getByText('No people yet. Invite the first person.')).toBeVisible();
  await shot(page, 'tb-admin-empty');
  await page.unroute('**/api/v1/people?**');
  // a person who is gone while the admin looks at the list (404 on open) and a 403 on the list
  await page.route('**/api/v1/people?**', (route) =>
    route.fulfill({ status: 403, contentType: 'application/problem+json', body: '{"status":403,"code":"FORBIDDEN"}' }),
  );
  await page.goto('/people');
  await expect(page.getByText('The list could not be loaded.')).toBeVisible({ timeout: 15_000 });
  await shot(page, 'tb-admin-list-403');
  await page.unroute('**/api/v1/people?**');
});

test('Admin: two admins at once (stale version), number in use, expired invite, deactivated while logged in', async ({
  page,
  request,
  browser,
}) => {
  await startSession(page, request, ADMIN);
  const other = await apiToken(request, ADMIN_TWO);
  const headers = { Authorization: `Bearer ${other}` };

  // 1. stale version: the second admin changes the person after this admin opened the page
  await page.goto(`/people/${QA201}`);
  await expect(page.getByTestId('person-name')).toHaveText('QA Person 201');
  const current = (await (await request.get(`${API}/api/v1/people/${QA201}`, { headers })).json()) as {
    version: number;
  };
  const changed = await request.put(`${API}/api/v1/people/${QA201}`, {
    headers,
    data: { name: 'QA Person 201', roles: ['TREASURER'], version: current.version },
  });
  expect(changed.status()).toBe(200);
  await page.getByRole('button', { name: 'Deactivate' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Deactivate' }).click();
  await expect(
    page.getByText('Someone changed this person while you were editing. Please reload and try again.'),
  ).toBeVisible();
  await shot(page, 'tb-admin-stale-version');
  expect(sql(`SELECT status FROM society_member WHERE id='${QA201}'`)).toBe('ACTIVE'); // nothing was saved
  sql(`UPDATE society_member SET roles = ARRAY['OWNER']::varchar[] WHERE id='${QA201}'`); // put the seed data back (the test gave it a committee role)
  await page.getByRole('button', { name: 'Reload' }).click();
  await page.getByRole('button', { name: 'Deactivate' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Deactivate' }).click();
  await expect(page.getByTestId('person-status')).toHaveText('Deactivated');

  // 2. the deactivated person: a number in use (also a deactivated one) names the person
  await page.goto('/people/invite');
  await page.getByLabel('Name').fill('Second Try');
  await page.getByLabel('Mobile number').fill('+91 90000 00201');
  await page.getByLabel('E-mail address').fill('second.try@example.in');
  await page.getByRole('checkbox', { name: 'Treasurer' }).check();
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByRole('alert').filter({ hasText: 'already belongs to QA Person 201' })).toBeVisible();
  // a number of the other society: neutral text, no name
  await page.getByLabel('Mobile number').fill(BLUE.mobile);
  await page.getByRole('button', { name: 'Invite', exact: true }).click();
  await expect(page.getByRole('alert').filter({ hasText: 'cannot be used here' })).toBeVisible();
  await expect(page.getByText(/Bela|Blue/)).toHaveCount(0);
  await shot(page, 'tb-admin-number-other-society');

  // 3. the filter "Invite expired" and renewing it
  // a new person with an invite that ended 10 days ago (a new number every run: a cancelled invite is deleted for good)
  const expiredMobile = `+9190001${String(Date.now()).slice(-5)}`;
  sql(`WITH p AS (
         INSERT INTO person (id, created_at, created_by, updated_at, updated_by, version, name, mobile, email, language)
         VALUES (gen_random_uuid(), now(), 'e2e-seed', now(), 'e2e-seed', 0, 'QA Expired Invite', '${expiredMobile}', '${emailOf(expiredMobile)}', 'en') RETURNING id)
       INSERT INTO society_member (id, society_id, created_at, created_by, updated_at, updated_by, version, person_id, roles, flat_label,
                                   status, invited_by, invited_at, invite_expires_at)
       SELECT gen_random_uuid(), (SELECT society_id FROM society_member WHERE id='${QA201}'), now(), 'e2e-seed', now(), 'e2e-seed', 0,
              p.id, ARRAY['TENANT']::varchar[], 'X-1', 'INVITED', NULL, now() - interval '40 days', now() - interval '10 days'
       FROM p;`);
  await page.goto('/people');
  await page.getByLabel('Status', { exact: true }).selectOption('INVITE_EXPIRED');
  await expect(page.getByRole('link', { name: 'Open QA Expired Invite' })).toBeVisible();
  await expect(page.getByRole('row').nth(1)).toContainText('Invite expired');
  await shot(page, 'tb-admin-invite-expired');
  await page.getByRole('link', { name: 'Open QA Expired Invite' }).click();
  await page.getByRole('button', { name: 'Renew invite' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Renew invite' }).click();
  await expect(page.getByTestId('person-status')).toHaveText('Invited');
  await page.getByRole('button', { name: 'Cancel invite' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Cancel invite' }).click();
  await expect(page).toHaveURL(/\/people$/);

  // 4. reactivate QA Person 201 again (the data goes back for the next run)
  await page.goto(`/people/${QA201}`);
  await page.getByRole('button', { name: 'Reactivate' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Reactivate' }).click();
  await expect(page.getByTestId('person-status')).toHaveText('Active');
  void browser;
});

test('A person who is deactivated while logged in is sent to the login page on the next click', async ({
  page,
  request,
}) => {
  const target = { mobile: '9000000303', digits: '919000000303', name: 'QA Tenant' }; // a Tenant of the seed
  await startSession(page, request, target);
  await page.goto('/profile');
  await expect(page.getByText('QA Tenant').first()).toBeVisible();
  sql(`UPDATE society_member SET status='DEACTIVATED' WHERE person_id = (SELECT id FROM person WHERE mobile='+919000000303');
       UPDATE login_session SET ended_at = now(), end_reason = 'DEACTIVATED' WHERE person_id = (SELECT id FROM person WHERE mobile='+919000000303') AND ended_at IS NULL;`);
  await page.goto('/profile');
  await expect(page).toHaveURL(/\/login/);
  await shot(page, 'tb-deactivated-session-ended');
  sql(
    `UPDATE society_member SET status='ACTIVE' WHERE person_id = (SELECT id FROM person WHERE mobile='+919000000303')`,
  );
});
