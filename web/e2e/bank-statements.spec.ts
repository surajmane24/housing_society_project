import type { Locator, Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { problems } from './complaint-world';
import { sql } from './db';
import { checkScreen, cutWords, expect, logInAsAdmin, tablesCutOff, test } from './support';
import {
  cleanUpStatements,
  flatId,
  sampleDay,
  sampleFile,
  seedStatementBills,
  seedStatementFlats,
  shownDay,
} from './statement-world';

/**
 * F-012.1 T-17: the worked example of the requirements (4.1) in the browser, with the made-up sample: upload of the Excel file, columns, the 13 lines
 * against `expected.json`, choose, divide, two typed references, record in one run, reverse, upload again, and the payer that HSP remembers. On a
 * computer and on a phone; then once more with the keyboard alone (S-64 and S-65).
 */
const RAW = /\b(statements|billing|payments|validation|errors|common|menu)\.[a-zA-Z_.]+\b|\{\{/;
type Expected = {
  rowNumber: number;
  date: string;
  moneyIn: string;
  state: string;
  flat: string | null;
  ticked: boolean;
};
const EXPECTED = JSON.parse(
  readFileSync(
    path.resolve(import.meta.dirname, '../../packages/shared/test-fixtures/bank-statement/expected.json'),
    'utf8',
  ),
) as { lines: Expected[] };
const EXCEL = { name: 'statement.xlsx', mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' };
const TAB: Record<string, string> = { MATCHED: 'MATCHED', CHECK: 'CHECK', NO_MATCH: 'NO_MATCH' };

test.beforeEach(async ({ page, request }) => {
  seedStatementFlats();
  await logInAsAdmin(page, request);
  await seedStatementBills(page);
});
test.afterEach(() => expect(problems.splice(0)).toEqual([]));
test.afterAll(() => cleanUpStatements());

const button = (where: Page | Locator, name: string | RegExp) =>
  where.getByRole('button', { name, exact: typeof name === 'string' }).filter({ visible: true });
const row = (page: Page, n: number) =>
  page.locator('tbody tr').filter({ has: page.getByText(`Row ${n}`, { exact: true }) });
const openTab = async (page: Page, tab: string, count: number) => {
  await expect(page.getByTestId(`tab-${tab}`)).toContainText(String(count));
  await page.getByTestId(`tab-${tab}`).click();
  await expect(page.locator('tbody tr')).toHaveCount(count);
};
const rupees = (amount: string) =>
  `₹${Number(amount).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
const paidByFlat = () =>
  Object.fromEntries(
    ['A-301', 'A-302', 'B-302'].map((label) => [
      label,
      sql(
        `SELECT count(*) || ' ' || coalesce(sum(amount), 0) FROM payment WHERE status = 'RECORDED' AND flat_id = '${flatId(label)}'`,
      ),
    ]),
  );

for (const size of [
  { width: 1280, height: 800 },
  { width: 390, height: 844 },
]) {
  test(`the worked example with the Excel file, ${size.width} px wide`, async ({ page }) => {
    test.setTimeout(180_000);
    await page.setViewportSize(size);

    await test.step('upload: columns first, then the figures, and nothing is kept before "Continue"', async () => {
      await page.goto('/bank-statements/upload');
      await page.getByLabel(/Statement from the bank/).setInputFiles({ ...EXCEL, buffer: sampleFile('xlsx') });
      await expect(page.getByLabel('Money in')).toHaveValue('5');
      await button(page, 'Use these columns').click();
      const figures = page.getByTestId('read-figures');
      for (const text of ['13 lines, ₹49,652.50', '1 line, ₹12,500.00', '1 (row 23)', '1 (row 8)'])
        await expect(figures).toContainText(text);
      expect(sql('SELECT count(*) FROM bank_statement')).toBe('0');
      await button(page, 'Continue').click();
      await page.waitForURL(/\/bank-statements\/[0-9a-f-]{36}$/);
    });
    const statement = page.url();

    await test.step('the 13 lines are what a person wrote down before HSP could read them', async () => {
      await expect(page.getByTestId('statement-sum')).toHaveText('13 lines, ₹49,652.50');
      await expect(page.getByTestId('ready')).toHaveText('3 payments are ready, together ₹10,500.00, for 3 flats.');
      for (const [state, tab] of Object.entries(TAB)) {
        const lines = EXPECTED.lines.filter((l) => l.state === state);
        await openTab(page, tab, lines.length);
        for (const line of lines) {
          const r = row(page, line.rowNumber);
          await expect(r).toContainText(shownDay(Number(line.date.slice(-2))));
          await expect(r).toContainText(rupees(line.moneyIn));
          await expect(r.getByRole('checkbox')).toHaveCount(line.ticked ? 1 : 0);
          if (line.flat) await expect(r.getByText(line.flat, { exact: true }).filter({ visible: true })).toBeVisible();
        }
      }
      expect(await tablesCutOff(page)).toEqual([]);
      expect(await cutWords(page.getByRole('group', { name: 'Lines by state' }))).toEqual([]);
    });

    await test.step('line 5 is interest: set aside', async () => {
      await openTab(page, 'NO_MATCH', 3);
      await button(row(page, 13), /^Set aside:/).click();
      await page.getByLabel('Reason').selectOption({ label: 'Interest' });
      await button(page.getByRole('alertdialog'), 'Set aside').click();
      await expect(page.getByTestId('tab-SET_ASIDE')).toContainText('1');
    });

    await test.step('line 2: B-302 with one press; line 4: divided between A-302 and B-302', async () => {
      await openTab(page, 'CHECK', 5);
      await button(row(page, 10), /^Choose B-302/).click();
      await expect(page.getByTestId('tab-CHECK')).toContainText('4');
      await button(row(page, 12), /^Divide/).click();
      const box = page.getByRole('alertdialog');
      for (const flat of ['A-302', 'B-302']) {
        await box.getByRole('checkbox', { name: `Choose ${flat}` }).check();
        await box.getByLabel(`Amount for ${flat}`).fill('3500');
      }
      await expect(box.getByTestId('rest-to-place')).toContainText('₹0.00');
      await button(box, 'Divide the line').click();
      await expect(box).toBeHidden();
      await expect(page.getByTestId('tab-CHECK')).toContainText('3');
    });

    await test.step('lines 8 and 9 have no reference: each gets its own, the same one is refused', async () => {
      await openTab(page, 'MATCHED', 7);
      await expect(row(page, 12)).toContainText('Each receipt carries the main owner of its own flat.');
      const box = page.getByRole('alertdialog');
      const type = async (n: number, reference: string) => {
        await box.getByLabel('Reference').fill(reference);
        await button(box, 'Save').click();
      };
      await button(row(page, 17), /^Type reference/).click();
      await type(17, 'CASHIER000017');
      await expect(box).toBeHidden();
      await button(row(page, 18), /^Type reference/).click();
      await type(18, 'CASHIER000017');
      await expect(box.getByRole('alert')).toBeVisible();
      await type(18, 'CASHIER000018');
      await expect(box).toBeHidden();
      await expect(page.getByTestId('ready')).toHaveText('8 payments are ready, together ₹23,000.00, for 3 flats.');
    });
    await checkScreen(page, `f0121-matched-from-${size.width}`, RAW);
    await page.setViewportSize(size);

    await test.step('everything that is ready is recorded in one run, after one question', async () => {
      await button(page, 'Record').click();
      const box = page.getByRole('alertdialog');
      await expect(box).toContainText('Record 8 payments of ₹23,000.00 for 3 flats?');
      expect(sql('SELECT count(*) FROM payment')).toBe('0');
      await button(box, 'Record payments').click();
      await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
      await expect(page.getByTestId('run-recorded')).toHaveText('8 payments recorded, together ₹23,000.00.');
      for (const other of ['run-failed', 'run-changed', 'run-other'])
        await expect(page.getByTestId(other)).toBeHidden();
      expect(paidByFlat()).toEqual({ 'A-301': '3 5500.00', 'A-302': '2 7000.00', 'B-302': '3 10500.00' });
      // the day the bank wrote, not the day of the recording (BR-8)
      expect(sql("SELECT min(received_on) || ' ' || max(received_on) FROM payment")).toBe(
        `${sampleDay(3)} ${sampleDay(9)}`,
      );
      expect(sql('SELECT count(*) FROM statement_record_run')).toBe('1');
    });

    await test.step('a payment shows its statement; reversed, its line is open again', async () => {
      await openTab(page, 'DONE', 7);
      await expect(
        row(page, 12)
          .getByRole('link', { name: /^Receipt/ })
          .filter({ visible: true }),
      ).toHaveCount(2);
      await checkScreen(page, `f0121-done-from-${size.width}`, RAW);
      await page.setViewportSize(size);
      await row(page, 9)
        .getByRole('link', { name: /^Receipt/ })
        .filter({ visible: true })
        .click();
      const origin = page.getByTestId('payment-origin');
      await expect(origin).toContainText('Current account ··4321');
      await expect(origin).toContainText(shownDay(3));
      await checkScreen(page, `f0121-origin-from-${size.width}`, RAW);
      await page.setViewportSize(size);
      await button(page, 'Reverse this payment').click();
      const box = page.getByRole('alertdialog');
      await box.getByLabel('Why is it reversed?').selectOption('ENTERED_BY_MISTAKE');
      await box.getByLabel(/Reason/).fill('Wrong flat');
      await button(box, 'Reverse payment').click();
      await expect(box).toBeHidden();
      await origin.getByRole('link').click();
      await page.waitForURL(statement);
      await expect(page.getByTestId('tab-DONE')).toContainText('6');
      // the dues are paid, so "amount equals the dues" is no sign any more: lines 3 and 6 have no match now, line 11 and the reversed one are left
      await openTab(page, 'CHECK', 2);
      await expect(row(page, 9)).toContainText(/reversed/i);
      await checkScreen(page, `f0121-reversed-from-${size.width}`, RAW);
      await page.setViewportSize(size);
      expect(paidByFlat()['A-302']).toBe('1 3500.00');
    });

    await test.step('the same file again adds nothing (AC-4.1)', async () => {
      await page.goto('/bank-statements/upload');
      await page.getByLabel(/Statement from the bank/).setInputFiles({ ...EXCEL, buffer: sampleFile('xlsx') });
      await expect(page.getByText('13 lines were already known and are not added again.')).toBeVisible();
      await button(page, 'Continue').click();
      await expect(page.getByText(/This file has no new line/)).toBeVisible();
      expect(sql('SELECT count(*) FROM statement_line')).toBe('13');
    });

    await test.step('the next payment of the same payer is matched by what HSP remembers (4.1, US-8)', async () => {
      // another reference and another amount: the same amount for the same flat so near would be "maybe already recorded"
      const buffer = sampleFile('csv', (text) =>
        text.replace(/^.*RAJU PATIL.*$/m, (line) =>
          line.replaceAll('633700000002', '633700000099').replace('3,500.00', '3,400.00'),
        ),
      );
      await page.goto('/bank-statements/upload');
      await page
        .getByLabel(/Statement from the bank/)
        .setInputFiles({ name: 'next.csv', mimeType: 'text/csv', buffer });
      await expect(page.getByText('12 lines were already known and are not added again.')).toBeVisible();
      await button(page, 'Continue').click();
      await page.waitForURL((url) => /\/bank-statements\/[0-9a-f-]{36}$/.test(url.href) && url.href !== statement);
      await openTab(page, 'MATCHED', 1);
      await expect(row(page, 10).getByText('B-302', { exact: true }).filter({ visible: true })).toBeVisible();
      await expect(row(page, 10)).toContainText(/remembered payer/i);
    });
  });
}

/** Uploads the sample and gives its cheque (row 14) to A-301. */
async function chequeWithItsFlat(page: Page) {
  await page.goto('/bank-statements/upload');
  await page.getByLabel(/Statement from the bank/).setInputFiles({ ...EXCEL, buffer: sampleFile('xlsx') });
  await button(page, 'Use these columns').click();
  await button(page, 'Continue').click();
  await page.waitForURL(/\/bank-statements\/[0-9a-f-]{36}$/);
  await openTab(page, 'CHECK', 5);
  await button(row(page, 14), /^Choose A-301/).click();
  await expect(page.getByTestId('tab-MATCHED')).toContainText('6');
  await openTab(page, 'MATCHED', 6);
}

test('a cheque fills the payment form inside the tab, and no address holds or fills it (A-12)', async ({ page }) => {
  await chequeWithItsFlat(page);
  const form = `/dues/${flatId('A-301')}/pay`;
  const addresses: string[] = [];
  page.on('framenavigated', (frame) => addresses.push(frame.url()));
  page.on('request', (request) => addresses.push(request.url()));
  await row(page, 14)
    .getByRole('link', { name: /^Record cheque/ })
    .filter({ visible: true })
    .click();
  await page.waitForURL((url) => url.pathname === form);
  await expect(page.getByLabel('Amount')).toHaveValue('3500.00');
  await expect(page.getByLabel('Received on')).toHaveValue(sampleDay(6));
  await expect(page.getByLabel('Mode')).toHaveValue('CHEQUE');
  await expect(page.getByLabel('Cheque number')).toHaveValue('004512');
  await expect(page.getByLabel('Cheque date')).toHaveValue('');
  expect(new URL(page.url()).search).toBe('');
  expect(addresses.filter((a) => /004512|3500\.00|CHEQUE/.test(a))).toEqual([]);
  expect(await page.evaluate(() => window.sessionStorage.length)).toBe(0);

  await page.reload();
  await expect(page.getByLabel('Received from')).toHaveValue('Vijay Kulkarni');
  await expect(page.getByLabel('Amount')).toHaveValue('');
  await page.goto(`${form}?amount=3500.00&receivedOn=${sampleDay(6)}&mode=CHEQUE&chequeNumber=004512`);
  await expect(page.getByLabel('Received from')).toHaveValue('Vijay Kulkarni');
  await expect(page.getByLabel('Amount')).toHaveValue('');
  await expect(page.getByLabel('Mode')).toHaveValue('UPI');
  expect(sql('SELECT count(*) FROM payment')).toBe('0');
});

/** What has the focus: its name, and whether one can see that it has it. */
const focused = (page: Page) =>
  page.evaluate(() => {
    const e = document.activeElement as HTMLElement;
    const style = getComputedStyle(e);
    const box = e.getBoundingClientRect();
    const label = (e as HTMLInputElement).labels?.[0]?.textContent;
    return {
      name: (e.getAttribute('aria-label') ?? label ?? e.textContent ?? '').trim(),
      seen: box.width > 0 && box.height > 0 && (style.boxShadow !== 'none' || style.outlineStyle !== 'none'),
      body: e === document.body,
    };
  });
/** Goes on with the Tab key until something with this name has the focus. */
async function tabTo(page: Page, name: RegExp) {
  for (let i = 0; i < 120; i++) {
    await page.keyboard.press('Tab');
    const now = await focused(page);
    if (name.test(now.name)) {
      expect(now.seen, `${now.name}: the focus can be seen`).toBe(true);
      return;
    }
  }
  throw new Error(`the Tab key never reaches ${name}`);
}
/** Walks once through the page and returns what is never reached or has no visible focus. */
async function walk(page: Page) {
  const wanted = await page.evaluate(() => {
    const all = [...document.querySelectorAll<HTMLElement>('main a[href], main button, main input, main select')];
    const open = all.filter((e) => e.offsetParent !== null && !(e as HTMLButtonElement).disabled);
    open.forEach((e, i) => e.setAttribute('data-walk', String(i)));
    document.querySelector<HTMLElement>('header a, header button')!.focus(); // from the top of the page
    return open.length;
  });
  const reached: number[] = [];
  const unseen: string[] = [];
  for (let i = 0; i < wanted + 60; i++) {
    await page.keyboard.press('Tab');
    const at = await page.evaluate(() => document.activeElement?.getAttribute('data-walk'));
    if (at === null || at === undefined) {
      if (reached.length > 0) break;
      continue;
    }
    if (reached.includes(Number(at))) continue; // a date field or the file field has more than one stop
    reached.push(Number(at));
    const now = await focused(page);
    if (!now.seen) unseen.push(now.name);
  }
  expect(unseen, 'without a visible focus').toEqual([]);
  expect(reached, 'every control once, in the order of the page').toEqual([...Array(wanted).keys()]);
}

test('the whole way with the keyboard alone: upload, choose, record', async ({ page }) => {
  test.setTimeout(180_000);
  await page.goto('/bank-statements');
  await tabTo(page, /^Upload statement$/);
  await page.keyboard.press('Enter');
  await page.waitForURL(/\/upload$/);
  await expect(page.getByLabel(/Statement from the bank/)).toBeEnabled();
  await walk(page);
  await tabTo(page, /^Statement from the bank/);
  const chooser = page.waitForEvent('filechooser');
  await page.keyboard.press('Space');
  await (await chooser).setFiles({ ...EXCEL, buffer: sampleFile('xlsx') });
  await expect(button(page, 'Use these columns')).toBeVisible();
  await walk(page);
  await tabTo(page, /^Use these columns$/);
  await page.keyboard.press('Enter');
  await expect(button(page, 'Continue')).toBeEnabled();
  await tabTo(page, /^Continue$/);
  await page.keyboard.press('Enter');
  await page.waitForURL(/\/bank-statements\/[0-9a-f-]{36}$/);

  await expect(page.locator('tbody tr')).toHaveCount(5);
  await expect(button(page, 'Record')).toBeEnabled();
  await walk(page);

  // take a tick away and set it again with the space bar
  await tabTo(page, /^Record the line of/);
  await page.keyboard.press('Space');
  await expect(page.getByTestId('ready')).toContainText('2 payments are ready');
  await expect(row(page, 9).getByRole('checkbox')).toBeEnabled();
  await row(page, 9).getByRole('checkbox').focus();
  await page.keyboard.press('Space');
  await expect(page.getByTestId('ready')).toContainText('3 payments are ready');

  // a dialog keeps the focus inside, and gives it back to the button that opened it
  await page.getByTestId('tab-MATCHED').focus();
  await tabTo(page, /^Change name/);
  const opener = await focused(page);
  await page.keyboard.press('Enter');
  const box = page.getByRole('alertdialog');
  await expect(box).toBeVisible();
  for (let i = 0; i < 8; i++) {
    await page.keyboard.press('Tab');
    expect(await box.evaluate((e) => e.contains(document.activeElement))).toBe(true);
  }
  await page.keyboard.press('Escape');
  await expect(box).toBeHidden();
  await expect.poll(async () => (await focused(page)).name.slice(0, 80)).toBe(opener.name);

  // choose a flat: the line leaves the tab, and the focus stays in the list
  await page.getByTestId('tab-MATCHED').focus();
  await tabTo(page, /^Check/);
  await page.keyboard.press('Enter');
  await expect(page.locator('tbody tr')).toHaveCount(5);
  await tabTo(page, /^Choose B-302/);
  await page.keyboard.press('Enter');
  await expect(page.locator('tbody tr')).toHaveCount(4);
  await expect(page.getByTestId('line-notice')).toContainText('is now under "Matched"');
  expect((await focused(page)).body, 'the focus is not lost').toBe(false);
  expect(await page.getByTestId('statement-lines').evaluate((e) => e.contains(document.activeElement))).toBe(true);

  await page.evaluate(() => (document.activeElement as HTMLElement).blur());
  await tabTo(page, /^Record$/);
  await page.keyboard.press('Enter');
  await expect(box).toContainText('Record 4 payments of ₹14,000.00 for 3 flats?');
  await tabTo(page, /^Record payments$/);
  await page.keyboard.press('Enter');
  await expect(page.getByText('The recording is finished')).toBeVisible({ timeout: 60_000 });
  expect(sql('SELECT count(*) FROM payment')).toBe('4');
  expect((await focused(page)).body, 'the focus is not lost after the run').toBe(false);
});
