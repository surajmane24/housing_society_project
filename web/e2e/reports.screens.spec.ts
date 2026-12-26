import type { Page } from '@playwright/test';
import { cleanUp, seedReports } from './report-world';
import { ADMIN, checkScreen, expect, logInAsAdmin, setLanguage, test } from './support';

/**
 * F-012 AC-13.7, AC-13.8: S-59 to S-61 and the changed lists (S-24, S-27, S-30, S-45) at 1280 and 390 px in English, Hindi and Marathi. Nothing
 * scrolls sideways, no raw text key, every link and button has a name and every table column a heading. Screenshots: `f012-*` (`SCREENSHOTS` in support.ts).
 */
const RAW =
  /\b(dashboard|reports|export|dues|payments|billing|expenses|complaints|complaintCategory|complaintStatus|menu|validation|errors|common)\.[a-zA-Z.]+\b/;
const MOBILE = ADMIN.digits.slice(2);

test.beforeAll(seedReports);
test.afterAll(cleanUp);

async function check(page: Page, name: string) {
  await expect(page.getByRole('main').getByRole('status')).toHaveCount(0); // "Loading…"
  for (const role of ['link', 'button', 'columnheader'] as const)
    for (const one of await page.getByRole('main').getByRole(role).all())
      await expect(one, `${name}: a ${role} has a name`).toHaveAccessibleName(/\S/);
  await checkScreen(page, `f012-${name}`, RAW);
}

test('the screens of reports fit at both widths in three languages', async ({ page, request }) => {
  test.setTimeout(600_000);
  await logInAsAdmin(page, request);
  const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
  const month = `billDateFrom=${today.slice(0, 7)}-01&billDateTo=${today}`;
  for (const lang of ['en', 'hi', 'mr'] as const) {
    await setLanguage(page, MOBILE, lang);

    await page.goto('/dashboard');
    for (const id of ['part-collections', 'part-income', 'part-complaints', 'dues-OVER_90', 'spent-total', 'closed'])
      await expect(page.getByTestId(id)).toBeVisible();
    await expect(page.getByTestId('dues-overdue')).toContainText('₹99,04,170.81');
    await check(page, `s59-dashboard-${lang}`);

    await page.goto('/reports');
    await expect(page.locator('main a[href="/reports/collections-expenses"]')).toBeVisible();
    await check(page, `reports-${lang}`);

    await page.goto('/reports/collections-expenses');
    await expect(page.getByTestId('year-spent-total')).toBeVisible();
    await check(page, `s60-collections-expenses-${lang}`);

    await page.goto('/reports/complaint-statistics');
    await expect(page.locator('main tbody tr')).toHaveCount(12);
    await check(page, `s61-complaint-statistics-month-${lang}`);
    await page.locator('#statistics-period').selectOption({ index: 0 });
    await expect(page.locator('main tbody tr')).toHaveCount(12);
    await check(page, `s61-complaint-statistics-year-${lang}`);

    await page.goto(`/bills?month=all&status=ISSUED&${month}`);
    await expect(page.getByTestId('bills-summary')).toContainText('₹11,253.25');
    await check(page, `s24-bills-${lang}`);

    await page.goto('/dues?overdueOnly=true');
    await expect(page.getByTestId('dues-summary')).toContainText('₹99,04,170.81');
    await check(page, `s27-dues-overdue-${lang}`);

    await page.goto('/payments');
    await expect(page.getByTestId('payments-summary')).toBeVisible();
    // "Export" without a period: the screen asks for it and sends nothing
    await page.getByRole('button', { name: /^(Export|एक्सपोर्ट)$/ }).click();
    await expect(page.getByRole('main').getByRole('alert')).toBeVisible();
    await check(page, `s30-payments-${lang}`);

    await page.goto('/expenses');
    await expect(page.getByTestId('expenses-summary')).toBeVisible();
    await page.locator('#expenses-year').selectOption({ index: 1 });
    await expect(page.locator('#expenses-month')).toHaveValue('');
    await expect(page.getByTestId('expenses-summary')).toBeVisible();
    await check(page, `s45-expenses-year-${lang}`);
  }
});
