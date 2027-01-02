import type { Browser, Locator, Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { act, problems, watchPage } from './complaint-world';
import { sql } from './db';
import { cleanUpStatements, flatId, sampleDay, seedStatementBills, seedStatementFlats } from './statement-world';
import { ADMIN, checkScreen, expect, logIn, logInAsAdmin, setLanguage, tablesCutOff, test, text } from './support';

/**
 * F-012.1, tester: two people on one statement in two browsers, a page that is left while it records, the cheque and the way back, who sees what,
 * empty, busy and error states, and the screens S-63 to S-67 in three languages. Every line is made up.
 */
const RAW = /\b(statements|billing|payments|validation|errors|common|menu)\.[a-zA-Z_.]+\b|\{\{/;
const TREASURER = { mobile: '90000 00301', digits: '9000000301' };
const COMMITTEE = { mobile: '90000 00302', digits: '9000000302' };
const OWNER = { mobile: '90000 00761', digits: '9000000761' };

test.beforeEach(async ({ page, request }) => {
  sql(readFileSync(path.resolve(import.meta.dirname, 'seed-qa-roles.sql'), 'utf8'));
  seedStatementFlats();
  await logInAsAdmin(page, request);
  await seedStatementBills(page);
});
test.afterEach(() => expect(problems.splice(0)).toEqual([]));
test.afterAll(() => {
  sql(`UPDATE person SET language = 'en' WHERE mobile = '+91${ten(ADMIN.digits)}'`);
  cleanUpStatements();
});

const button = (where: Page | Locator, name: string | RegExp) =>
  where.getByRole('button', { name, exact: typeof name === 'string' }).filter({ visible: true });
const row = (page: Page, n: number) =>
  page.locator('tbody tr').filter({ has: page.getByText(`Row ${n}`, { exact: true }) });
const day = (n: number) => sampleDay(n).split('-').reverse().join('/');
const file = (rows: string[]) => ({
  name: 'tester.csv',
  mimeType: 'text/csv',
  buffer: Buffer.from(`Txn Date,Narration,Chq/Ref No,Withdrawal Amt,Deposit Amt\n${rows.join('\n')}\n`, 'utf8'),
});
/** A number as the database has it, behind +91. */
const ten = (digits: string) => digits.slice(-10);
const live = () => sql("SELECT count(*) || ' ' || coalesce(sum(amount), 0) FROM payment WHERE status = 'RECORDED'");

/** Saves these rows as a statement and ends on its page. */
async function upload(page: Page, rows: string[]) {
  await page.goto('/bank-statements/upload');
  await page.getByLabel(/Statement from the bank/).setInputFiles(file(rows));
  await button(page, 'Use these columns').or(button(page, 'Continue')).first().click();
  if (await page.getByLabel('Money in').isVisible()) await expect(page.getByLabel('Money in')).toBeHidden();
  if (!/\/bank-statements\/[0-9a-f-]{36}$/.test(page.url())) await button(page, 'Continue').click({ timeout: 10_000 });
  await page.waitForURL(/\/bank-statements\/[0-9a-f-]{36}$/);
  return page.url();
}

const many = (n: number) =>
  Array.from({ length: n }, (_, i) => `${day(1 + (i % 9))},UPI/CR/PART/A-302 DEC,BROWSER${1000 + i},,${10 + i}.00`);

async function treasurer(browser: Browser, request: Parameters<typeof logIn>[1]) {
  const page = await logIn(browser, request, TREASURER);
  watchPage(page);
  return page;
}

test('two people on one statement: the second change is refused, and both pressing "Record" gives each payment once', async ({
  page,
  browser,
  request,
}) => {
  const url = await upload(page, [
    `${day(3)},NEFT CR SOMEBODY FLAT 302,TWICE00001,,500.00`,
    `${day(4)},UPI/CR/A-301 DEC,TWICE00002,,700.00`,
    `${day(4)},UPI/CR/B-302 DEC,TWICE00003,,900.00`,
  ]);
  const other = await treasurer(browser, request);
  await other.goto(url);
  for (const p of [page, other]) {
    await p.getByTestId('tab-CHECK').click();
    await expect(button(row(p, 2), /^Choose A-302/)).toBeVisible();
  }
  await button(row(page, 2), /^Choose A-302/).click();
  await expect(page.getByTestId('tab-MATCHED')).toContainText('3');
  await button(row(other, 2), /^Choose B-302/).click();
  await expect(other.getByText(/Someone changed this/).first()).toBeVisible();
  expect(sql('SELECT flat_id FROM statement_line_part')).toBe(flatId('A-302'));

  await page.reload();
  await other.reload();
  for (const p of [page, other]) {
    await button(p, 'Record').click();
    await expect(p.getByRole('alertdialog')).toContainText('Record 3 payments of ₹2,100.00 for 3 flats?');
  }
  await Promise.all([page, other].map((p) => button(p.getByRole('alertdialog'), 'Record payments').click()));
  await expect.poll(live, { timeout: 30_000 }).toBe('3 2100.00');
  await page.waitForTimeout(1_000);
  expect(live()).toBe('3 2100.00');
  await other.screenshot({ path: 'test-results/two-people.png', fullPage: true });
  await other.context().close();
});

test('the page is closed while it records: what is recorded stays, and "Record" goes on with the rest', async ({
  page,
}) => {
  const url = await upload(page, many(80));
  await button(page, 'Record').click();
  await expect(page.getByRole('alertdialog')).toContainText('80 payments');
  await button(page.getByRole('alertdialog'), 'Record payments').click();
  await expect.poll(() => Number(live().split(' ')[0]), { timeout: 30_000, intervals: [50] }).toBeGreaterThan(0);
  await page.goto('/bank-statements');
  await page.waitForTimeout(4_000); // the step that was asked for ends on the server
  const left = Number(live().split(' ')[0]);
  expect(left).toBeGreaterThan(0);
  expect(left).toBeLessThan(80);

  await page.goto(url);
  await expect(page.getByTestId('tab-DONE')).toContainText(String(left));
  await expect(page.getByTestId('ready')).toContainText(`${80 - left} payments are ready`);
  await button(page, 'Record').click();
  await button(page.getByRole('alertdialog'), 'Record payments').click();
  await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
  expect(live()).toBe(`80 ${(80 * 10 + (79 * 80) / 2).toFixed(2)}`);
  expect(sql('SELECT count(DISTINCT reference) FROM payment')).toBe('80');
});

test('the connection breaks during a step: "Continue" goes on, and nothing is recorded twice', async ({ page }) => {
  await upload(page, many(60));
  let broken = 0;
  await page.route('**/bank-statement-record-runs/*/next', async (route) => {
    broken++;
    if (broken !== 2) return route.continue();
    await route.fetch(); // the server did it, the answer never comes back
    return route.abort('connectionreset');
  });
  await button(page, 'Record').click();
  await button(page.getByRole('alertdialog'), 'Record payments').click();
  await expect(button(page, 'Continue')).toBeVisible({ timeout: 30_000 });
  await checkScreen(page, 't-f0121-run-broken', RAW);
  await button(page, 'Continue').click();
  await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
  await expect(page.getByTestId('run-recorded')).toContainText('60 payments recorded');
  expect(live()).toBe(`60 ${(60 * 10 + (59 * 60) / 2).toFixed(2)}`);
});

test('a cheque is recorded from its line; back on the statement the line asks, and one press ends it (deviation 35)', async ({
  page,
}) => {
  const url = await upload(page, [`${day(5)},CLG DEP A-301,,,3500.00`]);
  await expect(page.getByRole('checkbox')).toHaveCount(0);
  await row(page, 2)
    .getByRole('link', { name: /^Record cheque/ })
    .filter({ visible: true })
    .click();
  await page.waitForURL(/\/pay$/);
  await expect(page.getByLabel('Amount')).toHaveValue('3500.00');
  await page.getByLabel('Cheque number').fill('004512');
  await page.getByLabel('Cheque date').fill(sampleDay(3));
  await page.getByLabel(/^Bank/).fill('Sample Bank');
  await checkScreen(page, 't-f0121-cheque-form', RAW);
  await button(page, 'Record payment').click();
  await expect.poll(live).toBe('1 3500.00');
  await page.goto(url);
  await page.getByTestId('tab-CHECK').click();
  await expect(row(page, 2)).toContainText(/Maybe already recorded/);
  await button(row(page, 2), /^It is this receipt/).click();
  await expect(page.getByTestId('tab-SET_ASIDE')).toContainText('1');
  expect(live()).toBe('1 3500.00');
});

test('only Society Admin and Treasurer see bank statements', async ({ page, browser, request }) => {
  const url = await upload(page, [`${day(4)},UPI/CR/A-301 SECRET WORDS,ROLES00001,,700.00`]);
  await page.goto('/bank-statements');
  await expect(page.getByRole('link', { name: /^Bank statements/ }).first()).toBeVisible();
  for (const who of [COMMITTEE, OWNER]) {
    const other = await logIn(browser, request, who);
    await expect(other.getByRole('link', { name: /^Bank statements/ })).toHaveCount(0);
    for (const address of [
      url,
      '/bank-statements',
      '/bank-statements/upload',
      '/bank-statements/accounts',
      '/bank-statements/payers',
    ]) {
      await other.goto(address);
      await expect(other.locator('main')).toBeVisible();
      await other.waitForTimeout(700);
      await expect(other.locator('body')).not.toContainText('SECRET WORDS');
      await expect(other.locator('body')).not.toContainText('Current account');
      await expect(other.getByLabel(/Statement from the bank/)).toHaveCount(0);
    }
    await other.screenshot({ path: `test-results/refused-${who.digits}.png` });
    await other.context().close();
  }
  const other = await treasurer(browser, request);
  await other.goto(url);
  await expect(other.locator('main')).toContainText('SECRET WORDS');
  await other.context().close();
});

test('S-63 to S-67 in English, Hindi and Marathi: empty, filled, a refused file, no connection', async ({ page }) => {
  test.setTimeout(300_000);
  const url = await upload(page, [
    `${day(1)},"UPI/CR/633700000801/SUNITA RAO/ABCD/sunita@bank/A-301 DEC",633700000801,,3500.00`,
    `${day(2)},"NEFT CR 633700000802 MEENA JOSHI FLAT 302",633700000802,,"1,23,456.00"`,
    `${day(3)},"<b>रखरखाव</b> =1+1 https://example.in/${'X'.repeat(90)}",633700000803,,0.01`,
    `${day(4)},"BY TRANSFER MAINT B302",,,3500.00`,
    `${day(5)},"CHQ DEP 004512 A-302",,,3500.00`,
    `${day(6)},"CASH DEP CDM",,,812.00`,
  ]);
  const screens: [string, string][] = [
    ['s65', url],
    ['s63', '/bank-statements'],
    ['s64', '/bank-statements/upload'],
    ['s66', '/bank-statements/accounts'],
    ['s67-empty', '/bank-statements/payers'],
  ];
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, ten(ADMIN.digits), code);
    for (const [name, address] of screens) {
      await page.goto(address);
      await expect(page.locator('main h1, main h2').first()).toBeVisible();
      await expect(page.getByRole('link', { name: text(code, 'menu.bankStatements') }).first()).toBeVisible(); // it is really this language
      await page.waitForLoadState('networkidle');
      await checkScreen(page, `t-f0121-${name}-${code}`, RAW);
      if (name === 's65') {
        for (const tab of ['CHECK', 'NO_MATCH', 'MATCHED']) {
          await page.getByTestId(`tab-${tab}`).click();
          await page.waitForLoadState('networkidle');
          await checkScreen(page, `t-f0121-${name}-${tab}-${code}`, RAW);
          for (const width of [1280, 390]) {
            await page.setViewportSize({ width, height: 844 });
            expect(await tablesCutOff(page)).toEqual([]);
          }
          await page.setViewportSize({ width: 1280, height: 800 });
        }
      }
      if (name === 's64') {
        await page.locator('input[type=file]').setInputFiles({
          name: 'statement.xlsx',
          mimeType: 'application/pdf',
          buffer: Buffer.from('%PDF-1.7 made up'),
        });
        await expect(page.locator('main [role=alert]').first()).toBeVisible();
        await checkScreen(page, `t-f0121-${name}-pdf-${code}`, RAW);
      }
    }
    await page.goto(url);
    await expect(page.getByTestId('ready')).toBeVisible();
    await page.route('**/api/v1/**', (route) => route.abort());
    await page.getByTestId('tab-CHECK').click();
    await expect(page.locator('main [role=alert]').first()).toBeVisible({ timeout: 30_000 });
    await checkScreen(page, `t-f0121-offline-${code}`, RAW);
    await page.unroute('**/api/v1/**');
    expect(text(code, 'statements.run.keepOpen').length).toBeGreaterThan(20);
  }
  expect(await page.evaluate(() => document.querySelectorAll('main b, main a[href*="example.in"]').length)).toBe(0);
});

test('the remembered payers, and the lists that were repaired in T-0, in three languages', async ({
  page,
  browser,
  request,
}) => {
  test.setTimeout(300_000);
  await upload(page, [
    `${day(3)},"UPI/CR/633700000811/SUNITA RAO/ABCD/a.very.long.payer.name.that.never.ends.0001@bank/A-301 DEC",633700000811,,3500.00`,
    `${day(3)},"UPI/CR/633700000812/RAJU/ABCD/raju@bank/B-302 DEC",633700000812,,1250.50`,
  ]);
  await button(page, 'Record').click();
  await button(page.getByRole('alertdialog'), 'Record payments').click();
  await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
  const owner = await logIn(browser, request, OWNER);
  watchPage(owner);
  const bill = sql(`SELECT id FROM bill WHERE flat_id = '${flatId('A-301')}'`);
  const screens: [Page, string, string, string][] = [
    [page, 's67', '/bank-statements/payers', 'menu.bankStatements'],
    [page, 'dues', '/dues', 'menu.billing'],
    [page, 'flat-account', `/dues/${flatId('A-301')}`, 'menu.billing'],
    [page, 'bills', '/bills', 'menu.billing'],
    [page, 'bill', `/bills/${bill}`, 'menu.billing'],
    [page, 'bill-runs', '/billing/runs', 'menu.billing'],
    [page, 'payments', '/payments', 'menu.billing'],
    [owner, 'my-dues', '/my-dues', 'menu.myDues'],
    [owner, 'my-bills', '/my-bills', 'menu.myBills'],
  ];
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, ten(ADMIN.digits), code);
    await setLanguage(owner, OWNER.digits, code);
    for (const [who, name, address, item] of screens) {
      await who.goto(address);
      await expect(who.getByRole('link', { name: text(code, item) }).first()).toBeVisible();
      await who.waitForLoadState('networkidle');
      await checkScreen(who, `t-f0121-${name}-${code}`, RAW);
      await who.setViewportSize({ width: 390, height: 844 });
      expect(await tablesCutOff(who), `${name} ${code}`).toEqual([]);
      await who.setViewportSize({ width: 1280, height: 800 });
    }
    // a list that a limit refuses says how long to wait (B-131)
    await page.route('**/api/v1/bills?**', (route) =>
      route.fulfill({
        status: 429,
        contentType: 'application/problem+json',
        headers: { 'Access-Control-Allow-Origin': '*', 'Retry-After': '90' },
        body: JSON.stringify({
          status: 429,
          code: 'RATE_LIMITED',
          title: 'x',
          type: 'urn:x',
          limit: 'requests',
          retryAfterSeconds: 90,
        }),
      }),
    );
    await page.goto('/bills');
    await expect(page.locator('main [role=alert]').first()).toContainText(/\d/, { timeout: 30_000 });
    await checkScreen(page, `t-f0121-bills-refused-${code}`, RAW);
    await page.unroute('**/api/v1/bills?**');
  }
  await owner.context().close();
});

test('round 2: what asks says why in three languages, one press records only the sure lines, and the form asks for a reference without zeros', async ({
  page,
}) => {
  test.setTimeout(300_000);
  await act(page, 'POST', '/payments', {
    flatId: flatId('B-302'),
    amount: '640.00',
    mode: 'UPI',
    receivedOn: sampleDay(4),
    reference: 'UTR635000000104',
    receivedFrom: 'Somebody',
  });
  const url = await upload(page, [
    `${day(2)},MAINT A-301 DEC,0000635000000101,,610.00`,
    `${day(3)},MAINT A-301 AND FLAT NO 302,0000635000000102,,620.00`,
    `${day(3)},A-302 TOWER TWO,0000635000000103,,630.00`,
    `${day(4)},UPI/CR/635000000104/SOMEBODY/ABCD/x@bank/B-302,635000000104,,640.00`,
    `${day(5)},NEFT RETURN B-302 ACCOUNT CLOSED,0000635000000105,,650.00`,
  ]);
  const signs = ['TEXT_NOT_CLEAR', 'MONEY_BACK'].map((s) => `statements.sign.${s}`);
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, ten(ADMIN.digits), code);
    await page.goto(url);
    await page.getByTestId('tab-CHECK').click();
    await expect(page.getByTestId('tab-CHECK')).toContainText('4');
    for (const key of signs)
      await expect(page.locator('main').getByText(text(code, key)).filter({ visible: true }).first()).toBeVisible();
    const alike = text(code, 'statements.known.REFERENCE_ALIKE').split('}}').at(-1)!.trim();
    await expect(page.locator('main').getByText(alike).filter({ visible: true }).first()).toBeVisible();
    await checkScreen(page, `t-f0121-r2-check-${code}`, RAW);
    for (const width of [1280, 390]) {
      await page.setViewportSize({ width, height: 844 });
      expect(await tablesCutOff(page), `${code} ${width}`).toEqual([]);
    }
    await page.setViewportSize({ width: 1280, height: 800 });
  }
  await button(page, 'Record').click();
  await expect(page.getByRole('alertdialog')).toContainText('Record 1 payment');
  await button(page.getByRole('alertdialog'), 'Record payments')
    .or(button(page.getByRole('alertdialog'), 'Record payment'))
    .click();
  await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
  expect(live()).toBe('2 1250.00');

  // F-005: the same transfer typed by hand as the phone of the payer shows it
  await page.goto(`/dues/${flatId('A-301')}/pay`);
  await page.getByLabel('Amount').fill('610.00');
  await page.getByLabel(/^Reference/).fill('635000000101');
  await button(page, 'Record payment').click();
  await expect(
    page
      .getByText(/This reference is already on receipt .* of flat A-301/)
      .filter({ visible: true })
      .first(),
  ).toBeVisible();
  await checkScreen(page, 't-f0121-r2-form-asks', RAW);
  expect(live()).toBe('2 1250.00');
});
