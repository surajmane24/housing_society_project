import type { Browser, Page } from '@playwright/test';
import { mkdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { recordPayment, setUpBillingAndGenerate } from './billing-world';
import { act, watchPage } from './complaint-world';
import { sql } from './db';
import { ADMIN, cutWords, expect, fitsTheWidth, logIn, logInAsAdmin, setLanguage, test, text, WEB } from './support';

/**
 * B-024: the main screens in Hindi and in Marathi at 1280 and 390 px, for the person who reads the texts (`pnpm --filter @hsp/web e2e:pictures`, web/README.md).
 * Everything on them is invented: the people of `seed-billing.sql` and what is typed below. While it takes a picture it also looks for what a reader
 * should not have to find: a raw text key, a page wider than the window, a word cut in two, a text that does not fit into its place, and words in Latin
 * letters that nobody typed. It prints them; it repairs nothing.
 */
const FOLDER = process.env.E2E_PICTURES_DIR ?? path.resolve(import.meta.dirname, '../e2e-screenshots/pictures');
const WIDTHS = [
  [1280, 800],
  [390, 844],
] as const;
const BELA = { mobile: '9000000702', digits: '919000000702' };
const NINA = { mobile: '9000000705', digits: '919000000705' };
const RAW_KEY = /\b[a-z][A-Za-z]+(\.[a-z][A-Za-z]+)+\b/;
const NOTICE: Record<string, string> = { hi: 'शनिवार को पानी बंद रहेगा', mr: 'शनिवारी पाणीपुरवठा बंद राहील' };
const COMPLAINT: Record<string, string> = { hi: 'पानी की टंकी से रिसाव', mr: 'पाण्याच्या टाकीतून गळती' };
const FLAT_102 = 'b2000000-0000-4000-8000-000000000002';

const reset = () =>
  sql(`
    DELETE FROM delivery_attempt; DELETE FROM delivery; DELETE FROM inbox_item; DELETE FROM notification; DELETE FROM notification_request;
    DELETE FROM expense_settings; DELETE FROM notice_read; DELETE FROM complaint_reminder; DELETE FROM complaint_photo; DELETE FROM complaint_entry;
    DELETE FROM complaint; DELETE FROM complaint_counter; DELETE FROM stored_file; DELETE FROM upload_attempt; DELETE FROM expense; DELETE FROM notice;
    DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
    DELETE FROM bill_late_fee; DELETE FROM bill_line; DELETE FROM bill; DELETE FROM one_time_charge; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
    DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
    DELETE FROM flat_link; DELETE FROM tenancy; DELETE FROM flat; DELETE FROM wing;
    DELETE FROM refresh_token; DELETE FROM login_session; DELETE FROM login_code;
    DELETE FROM action_attempt; DELETE FROM society_member WHERE person_id IN (SELECT id FROM person WHERE mobile LIKE '+91900000070_');
    DELETE FROM known_device; DELETE FROM person WHERE mobile LIKE '+91900000070_';
    UPDATE person SET language = 'en' WHERE mobile = '+919000000101';
  `);

test.beforeAll(() => {
  reset();
  for (const file of ['seed-billing.sql', 'seed-payments.sql'])
    sql(readFileSync(path.resolve(import.meta.dirname, file), 'utf8'));
});
test.afterAll(reset);

/** One screen: where it is, and what to do before the picture is taken. */
interface Screen {
  name: string;
  path: string | ((code: string) => string);
  before?: (page: Page, code: string) => Promise<void>;
}

/** What somebody typed, names and codes: they stay as they are in every language. */
const TYPED =
  /https?:\S+|\S+@\S+|\b(BL|NEFT|UPI|PDF|HSP|OTP|SMS|JPEG|PNG|MB|GST|TDS|SGM|INV|C)(-?[A-Z]?\d*)\b|\b(Green|Meadows|Society|Asha|Patil|Rao|Bela|Joshi|Nina|Owner|Vikram|Shah|Meera|Billing|wing|Maintenance|Lift|repair|Sharma|Electricals|Water|tank|leaks|QA|Person|Ravi|Kulkarni)\b/g;

/** What a reader should not have to find on this page. */
async function look(page: Page): Promise<string[]> {
  const found = await page.evaluate(() => {
    const out: string[] = [];
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    while (walker.nextNode()) {
      const node = walker.currentNode as Text;
      const parent = node.parentElement!;
      if (/^(SCRIPT|STYLE|OPTION|NOSCRIPT)$/.test(parent.tagName) || !parent.getClientRects().length) continue;
      const box = getComputedStyle(parent);
      if (box.overflowX !== 'visible' && parent.scrollWidth > parent.clientWidth + 1)
        out.push(`does not fit: ${node.data.trim().slice(0, 60)}`);
    }
    return out;
  });
  for (const word of await cutWords(page.locator('main'))) found.push(`cut in two: ${word}`);
  const words = await page.locator('body').innerText();
  const latin = words.replace(TYPED, ' ').match(/[A-Za-z][A-Za-z.'-]*[A-Za-z]/g) ?? [];
  for (const word of new Set(latin)) found.push(`Latin letters: ${word}`);
  if (RAW_KEY.test(words.replace(TYPED, ' ')))
    found.push(`a text key: ${words.replace(TYPED, ' ').match(RAW_KEY)![0]}`);
  if (!(await fitsTheWidth(page))) found.push('the page is wider than the window');
  return found;
}

const seen = new Map<string, Set<string>>();

async function take(page: Page, code: string, name: string) {
  for (const [width, height] of WIDTHS) {
    await page.setViewportSize({ width, height });
    await page.waitForTimeout(250);
    const folder = path.join(FOLDER, code, String(width));
    mkdirSync(folder, { recursive: true });
    // the bell and the menu of the desktop stay where they are: the whole page is one picture
    await page.screenshot({
      path: path.join(folder, `${name}.png`),
      fullPage: true,
      animations: 'disabled',
      caret: 'hide',
    });
    for (const what of await look(page)) {
      const key = `${code} ${what}`;
      seen.set(key, (seen.get(key) ?? new Set()).add(`${name}@${width}`));
    }
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

async function takeAll(page: Page, mobile: string, code: string, screens: Screen[]) {
  await setLanguage(page, mobile, code);
  for (const screen of screens) {
    await page.goto(typeof screen.path === 'string' ? screen.path : screen.path(code));
    await page.waitForLoadState('networkidle');
    await expect(page.locator('main')).toBeVisible();
    await screen.before?.(page, code);
    await page.waitForLoadState('networkidle');
    await take(page, code, screen.name);
    await page.unrouteAll({ behavior: 'ignoreErrors' });
  }
}

async function login(browser: Browser) {
  for (const code of ['hi', 'mr']) {
    const context = await browser.newContext({ baseURL: WEB });
    await context.addInitScript((c) => window.localStorage.setItem('hsp.lang', c), code);
    const page = await context.newPage();
    await page.goto('/login');
    await page.waitForLoadState('networkidle');
    await take(page, code, '01-login');
    await context.close();
  }
}

const id = (statement: string) => sql(statement).split('\n')[0]!;
/** The button of the page is refused by a limit that is over in 9 minutes (B-105); no limit is used up. */
async function refusedByALimit(page: Page) {
  await page.route('**/api/v1/me/**', (route) =>
    route.request().method() === 'POST'
      ? route.fulfill({
          status: 429,
          headers: {
            'content-type': 'application/problem+json',
            'access-control-allow-origin': WEB,
            'access-control-allow-credentials': 'true',
          },
          body: JSON.stringify({
            status: 429,
            code: 'RATE_LIMITED',
            limit: 'changes',
            retryAfterSeconds: 540,
            detail: 'x',
          }),
        })
      : route.continue(),
  );
  await page.getByTestId('change-email').getByRole('button').first().click();
  await expect(page.getByRole('alert').first()).toBeVisible({ timeout: 30_000 });
}

test('the main screens in Hindi and Marathi', async ({ page, browser, request }) => {
  page.setDefaultTimeout(30_000);
  await login(browser);

  // ---- the data, typed on the English screens ----
  await logInAsAdmin(page, request);
  await setUpBillingAndGenerate(page);
  // these bills are of the month before and late; BL-101 was paid before its new owner Nina came, so she may not see that bill (B-052)
  sql(`UPDATE bill SET billing_month = billing_month - interval '1 month', bill_date = bill_date - 40, due_date = due_date - 40;
       UPDATE bill_run SET billing_month = billing_month - interval '1 month';
       UPDATE billing_settings SET first_billing_month = first_billing_month - interval '1 month';
       UPDATE flat_due SET due_date = due_date - 40;`);
  await recordPayment(page, 'BL-101', '1000.00', 'UPI1201', 'Asha Rao');
  await recordPayment(page, 'BL-102', '400.00', 'UPI1202', 'Bela Joshi');
  sql(`UPDATE flat_credit SET received_on = received_on - 3; UPDATE payment SET received_on = received_on - 3;`);
  await page.goto('/billing/runs');
  await page.getByRole('button', { name: 'Preview' }).click();
  await page.getByTestId('bill-preview').getByRole('button', { name: 'Generate 4 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Generate', exact: true }).click();
  await expect(page.getByText('4 bills were made.')).toBeVisible();

  await page.goto('/billing/charges/new');
  await page.getByLabel('Title', { exact: true }).fill('Lift repair');
  await page.getByLabel('Category').selectOption('REPAIRS');
  await page.getByLabel('Method').selectOption('FIXED_PER_FLAT');
  await page.getByLabel(/^Amount per flat/).fill('1500.00');
  await page.getByRole('button', { name: 'Preview', exact: true }).click();
  await page.getByRole('button', { name: 'Issue 4 bills' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Issue', exact: true }).click();
  await expect(page.getByTestId('charge-result')).toBeVisible();

  for (const [category, vendor, amount] of [
    ['REPAIRS_MAINTENANCE', 'Sharma Electricals', '12500.50'],
    ['WATER', 'Water tank', '4000'],
  ] as const) {
    await page.goto('/expenses/new');
    await page.getByLabel('Category').selectOption(category);
    await page.getByLabel('Paid to').fill(vendor);
    await page.getByLabel('Amount (₹)').fill(amount);
    await page.getByRole('button', { name: 'Save' }).click();
    await expect(page.getByTestId('expense-status')).toBeVisible();
  }

  const bela = await logIn(browser, request, BELA);
  watchPage(bela);
  watchPage(page);
  await bela.reload();
  await page.reload();
  const nina = await logIn(browser, request, NINA);

  // ---- a message is written in the language of its reader, so each language has its own events ----
  const complaints: Record<string, string> = {};
  const notices: Record<string, string> = {};
  const events = async (code: string) => {
    sql(
      `DELETE FROM inbox_item; UPDATE person SET language = '${code}' WHERE mobile IN ('+91${ADMIN.digits.slice(2)}', '+91${BELA.mobile}');`,
    );
    notices[code] = (
      await act(page, 'POST', '/notices', {
        title: NOTICE[code],
        text: NOTICE[code],
        category: 'WATER_ELECTRICITY',
        publish: true,
      })
    ).id;
    complaints[code] = (
      await act(bela, 'POST', '/my-complaints', {
        title: COMPLAINT[code],
        description: COMPLAINT[code],
        category: 'WATER_PLUMBING',
        about: 'FLAT',
        flatId: FLAT_102,
      })
    ).id;
    await act(page, 'POST', '/payments', {
      flatId: FLAT_102,
      amount: '100.00',
      mode: 'UPI',
      reference: `UPI13${code === 'hi' ? '01' : '02'}`,
      receivedFrom: 'Bela Joshi',
      receivedOn: sql("SELECT (now() AT TIME ZONE 'Asia/Kolkata')::date"),
    });
    // notice and receipt for Bela, the complaint for the Admin
    await expect
      .poll(() => Number(sql('SELECT count(*) FROM inbox_item')), { timeout: 60_000 })
      .toBeGreaterThanOrEqual(3);
  };

  // ---- the committee ----
  const errors = async (p: Page, code: string) => {
    await p.locator('#expense-vendor').fill('- Sharma');
    await p.locator('#expense-amount').fill('12,500');
    await p.getByRole('button', { name: text(code, 'common.save'), exact: true }).click();
  };
  const committee: Screen[] = [
    { name: '02-home', path: '/' },
    { name: '03-flats', path: '/flats' },
    { name: '04-people', path: '/people' },
    { name: '05-bills', path: '/bills' },
    {
      name: '06-bill',
      path: `/bills/${id(`SELECT id FROM bill WHERE flat_id = '${FLAT_102}' AND one_time_charge_id IS NULL ORDER BY billing_month DESC LIMIT 1`)}`,
    },
    { name: '07-dues', path: '/dues' },
    { name: '08-dues-of-a-flat', path: `/dues/${FLAT_102}` },
    { name: '09-record-a-payment', path: `/dues/${FLAT_102}/pay` },
    { name: '10-one-time-charges', path: '/billing/charges' },
    { name: '11-one-time-charge', path: `/billing/charges/${id('SELECT id FROM one_time_charge')}` },
    { name: '12-new-one-time-charge', path: '/billing/charges/new' },
    { name: '13-expenses', path: '/expenses' },
    { name: '14-expense', path: `/expenses/${id('SELECT id FROM expense ORDER BY amount DESC')}` },
    { name: '15-new-expense', path: '/expenses/new' },
    { name: '16-new-expense-with-errors', path: '/expenses/new', before: errors },
    { name: '17-complaints', path: '/complaints' },
    { name: '18-inbox', path: '/notifications' },
    { name: '19-a-limit', path: '/profile/email', before: refusedByALimit },
  ];

  // ---- a resident ----
  const resident: Screen[] = [
    { name: '20-home-of-an-owner', path: '/' },
    { name: '21-my-bills', path: '/my-bills' },
    { name: '22-my-dues-and-payments', path: '/my-dues' },
    { name: '23-my-payment', path: `/my-payments/${id("SELECT id FROM payment WHERE reference = 'UPI1202'")}` },
    { name: '24-notices', path: '/notices' },
    { name: '25-notice', path: (code) => `/notices/${notices[code]}` },
    { name: '26-my-complaints', path: '/my-complaints' },
    { name: '27-new-complaint', path: '/my-complaints/new' },
    { name: '28-complaint', path: (code) => `/complaints/${complaints[code]}` },
    { name: '29-inbox', path: '/notifications' },
    { name: '30-my-profile-and-notification-settings', path: '/profile' },
    { name: '31-change-my-address', path: '/profile/email' },
  ];
  const newOwner: Screen[] = [
    {
      name: '32-bill-with-earlier-dues',
      path: `/my-bills/${id("SELECT b.id FROM bill b JOIN flat f ON f.id = b.flat_id WHERE f.number = '101' AND b.one_time_charge_id IS NULL ORDER BY b.billing_month DESC")}`,
      before: async (p) => expect(p.getByTestId('late-fee-earlier')).toBeVisible(),
    },
  ];
  for (const code of ['hi', 'mr']) {
    await events(code);
    await takeAll(page, ADMIN.digits.slice(2), code, committee);
    await takeAll(bela, BELA.mobile, code, resident);
    await takeAll(nina, NINA.mobile, code, newOwner);
  }

  const list = [...seen].sort(([a], [b]) => a.localeCompare(b));
  console.log(list.map(([what, where]) => `${what}  [${[...where].join(', ')}]`).join('\n') || 'nothing found');
});
