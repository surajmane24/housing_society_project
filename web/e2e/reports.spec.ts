import type { Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import { CHETAN, cleanUp, FIGURES, OMKAR, seedReports, TANVI } from './report-world';
import { expect, logIn, logInAsAdmin, test } from './support';
import { sheetRows } from './xlsx';

/**
 * F-012 AC-3.9, AC-13.10 in the real browser: every link of the dashboard and of the complaint statistics is followed once and the list shows the
 * same number; a Treasurer exports the dues list and the file holds the same total; what a Committee member and an Owner see.
 */
test.beforeAll(seedReports);
test.afterAll(cleanUp);

/** Takes "₹1,234.50" to 1234.5, the way the Excel file holds it. */
const rupees = (amount: string) => Number(amount.replace(/[₹,]/g, ''));
const figure = (page: Page, id: string) => page.getByTestId(id).locator('dd').first();
const listRows = (page: Page) => page.locator('main tbody tr');

async function openDashboard(page: Page) {
  await page.getByRole('link', { name: 'Dashboard', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'Dashboard', level: 1 })).toBeVisible();
}

test('every figure that is a link opens the list with the same number (AC-3.9)', async ({ page, request }) => {
  test.setTimeout(300_000);
  await logInAsAdmin(page, request);
  await openDashboard(page);
  await expect(page.getByTestId('complaints-open')).toBeVisible();
  await expect(page.getByTestId('spent-by-category')).toBeVisible();
  await expect(figure(page, 'dues-total')).toBeVisible();
  const allLinks = async () =>
    (await page.locator('main a').evaluateAll((all) => all.map((a) => a.getAttribute('href')!))).sort();
  const offered = await allLinks();
  const followed: string[] = [];

  /** Presses the figure `id` that shows `value`, compares the list and comes back. */
  const follow = async (id: string, value: string, list: () => Promise<void>) => {
    await test.step(id, async () => {
      const link = page.getByTestId(id).getByRole('link');
      await expect(link).toContainText(value);
      const href = (await link.getAttribute('href'))!;
      followed.push(href);
      await link.click();
      await page.waitForURL((u) => u.pathname + u.search === href);
      await list();
      await page.goBack();
      await expect(page.getByTestId(id)).toBeVisible();
    });
  };
  const summary = (id: string, text: string) => () => expect(page.getByTestId(id)).toHaveText(text);
  const f = FIGURES;

  const bills = (count: number, total: string, unpaid: string) =>
    summary('bills-summary', `${count} bills · live total ${total} · unpaid ${unpaid}`);
  await follow('billed', f.billed, bills(10, f.billed, f.outstanding));
  await follow('billed-monthly', f.billedMonthly, bills(7, f.billedMonthly, '₹8,501.25'));
  await follow('billed-one-time', f.billedOneTime, bills(3, f.billedOneTime, '₹751.50'));
  await follow('outstanding', f.outstanding, bills(10, f.billed, f.outstanding));
  await expect(page.getByTestId('received')).toContainText('3 payments');
  await follow(
    'received',
    f.received,
    summary('payments-summary', `3 payments · total ${f.received} (reversed payments are not counted)`),
  );

  const dues = (id: string, value: string, flats: number, text: string) =>
    test.step(id, async () => {
      await expect(page.getByTestId(id)).toContainText(flats === 1 ? '1 flat' : `${flats} flats`);
      await follow(id, value, async () => {
        await expect(page.getByTestId('dues-summary')).toContainText(`Flats ${flats} · `);
        await expect(page.getByTestId('dues-summary')).toContainText(text);
      });
    });
  await dues('dues-total', f.totalDues, 24, `Dues ${f.totalDues}`);
  await dues('dues-overdue', f.overdue, 24, `overdue ${f.overdue}`);
  await dues('dues-advances', f.advances, 1, `advance ${f.advances}`);
  for (const [band, amount] of Object.entries(f.bands)) await dues(`dues-${band}`, amount, 6, `overdue ${amount}`);

  await expect(figure(page, 'difference')).toContainText(f.difference);
  await follow('spent', f.spent, summary('expenses-summary', `3 expenses · counted total ${f.spent}`));
  await follow('waiting', `1, ${f.waiting}`, async () => {
    await expect(page.getByTestId('expenses-summary')).toContainText('1 expense');
    await expect(listRows(page)).toHaveCount(1);
    await expect(listRows(page)).toContainText(f.waiting);
  });
  for (const [name, count, amount] of [
    ['Electricity', 2, f.categories.ELECTRICITY],
    ['Security', 1, f.categories.SECURITY],
  ] as const)
    await test.step(name, async () => {
      const row = page.getByTestId('spent-by-category').getByRole('row').filter({ hasText: name });
      await expect(row).toContainText(`${count}${amount}`);
      const href = (await row.getByRole('link').getAttribute('href'))!;
      followed.push(href);
      await row.getByRole('link').click();
      await page.waitForURL((u) => u.pathname + u.search === href);
      const found = count === 1 ? '1 expense' : `${count} expenses`;
      await expect(page.getByTestId('expenses-summary')).toHaveText(`${found} · counted total ${amount}`);
      await page.goBack();
      await expect(page.getByTestId('spent-by-category')).toBeVisible();
    });

  for (const [name, count] of Object.entries(f.complaints))
    await follow(`complaints-${name}`, String(count), async () => {
      await expect(page.getByTestId(`figure-${name}`)).toHaveText(String(count));
      await expect(listRows(page)).toHaveCount(count);
    });

  expect(followed.sort(), 'every link of the page was followed').toEqual(offered);
});

test('the numbers of the complaint statistics open the same number of complaints (AC-7.3, AC-3.9)', async ({
  page,
  request,
}) => {
  test.setTimeout(180_000);
  await logInAsAdmin(page, request);
  await page.goto('/reports/complaint-statistics');
  await expect(listRows(page)).toHaveCount(COMPLAINT_CATEGORIES.length + 1);
  const links = page.locator('main tbody a');
  await expect(links).toHaveCount(COMPLAINT_CATEGORIES.length);
  for (let i = 0; i < COMPLAINT_CATEGORIES.length; i++) {
    const href = (await links.nth(i).getAttribute('href'))!;
    const count = FIGURES.raised[new URLSearchParams(href.split('?')[1]).get('category')!] ?? 0;
    await expect(links.nth(i)).toContainText(String(count));
    await links.nth(i).click();
    await page.waitForURL((u) => u.pathname + u.search === href);
    if (count === 0) await expect(page.getByTestId('list-empty')).toBeVisible();
    else await expect(listRows(page)).toHaveCount(count);
    await page.goBack();
    await expect(links).toHaveCount(COMPLAINT_CATEGORIES.length);
  }
});

test('a Treasurer sees money only, follows a link and exports the dues list (AC-13.10)', async ({
  browser,
  request,
}) => {
  test.setTimeout(180_000);
  const page = await logIn(browser, request, TANVI);
  await openDashboard(page);
  await expect(page.locator('main h2')).toHaveText(['Bills and collections', 'Income and expenses']);
  await expect(page.locator('main')).not.toContainText(/complaint/i);
  const overdue = page.getByTestId('dues-overdue').getByRole('link');
  await expect(overdue).toContainText(FIGURES.overdue);
  await overdue.click();
  await expect(page.getByRole('heading', { name: 'Overdue dues (defaulters list)', level: 1 })).toBeVisible();
  await expect(page.getByTestId('dues-summary')).toContainText(`Flats 24 · `);
  await expect(page.getByTestId('dues-summary')).toContainText(`overdue ${FIGURES.overdue}`);

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Export', exact: true }).click(),
  ]);
  expect(download.suggestedFilename()).toMatch(/^HSP-overdue-dues-\d{4}-\d\d-\d\d\.xlsx$/);
  const rows = sheetRows(readFileSync(await download.path()));
  // all 24 flats, although the page of the list shows fewer; the amounts are numbers that add up to the figure of the dashboard
  const flats = rows.filter(([label]) => /^RP-\d+$/.test(String(label)));
  expect(flats).toHaveLength(24);
  const header = rows.find(([label]) => label === 'Flat')!;
  const paise = flats.reduce((sum, row) => sum + Math.round(Number(row[header.indexOf('Overdue amount')]) * 100), 0);
  expect(paise).toBe(Math.round(rupees(FIGURES.overdue) * 100));
  expect(rows).toContainEqual(['Number of flats', 24]);
  expect(rows).toContainEqual(['Total overdue', rupees(FIGURES.overdue)]);
  await page.context().close();
});

test('a Committee member sees the complaint part only (AC-3.3, AC-13.10)', async ({ browser, request }) => {
  const page = await logIn(browser, request, CHETAN);
  await openDashboard(page);
  await expect(page.locator('main h2')).toHaveText(['Complaints']);
  await expect(page.getByTestId('complaints-open')).toContainText('2');
  await expect(page.locator('main')).not.toContainText(/₹|dues|bill|spent/i);
  await page.context().close();
});

test('an Owner has no Dashboard and no Reports (AC-3.5, AC-13.10)', async ({ browser, request }) => {
  const page = await logIn(browser, request, OMKAR);
  await expect(page.getByRole('link', { name: 'My dues' }).first()).toBeVisible();
  for (const name of ['Dashboard', 'Reports'])
    await expect(page.getByRole('link', { name, exact: true })).toHaveCount(0);
  for (const path of ['/dashboard', '/reports', '/reports/collections-expenses', '/reports/complaint-statistics']) {
    await page.goto(path);
    await expect(page.getByText('You do not have access')).toBeVisible();
  }
  await page.context().close();
});
