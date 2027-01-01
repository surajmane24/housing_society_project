import { test as base, expect, type APIRequestContext, type Browser, type Locator, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { clearLoginLimits, sql } from './db';

export const API = process.env.E2E_API_URL ?? 'http://localhost:8080';
/** The web app under test; every spec uses this and `API`, so a run on other ports never reaches another stack. */
export const WEB = process.env.E2E_WEB_URL ?? 'http://localhost:3000';
export const MAILPIT = process.env.E2E_MAILPIT_URL ?? 'http://localhost:8025';
/**
 * Where `shot()` writes screenshots. Default: a git-ignored folder, so a normal run never changes the evidence of a feature
 * that was signed off (F-003/BUG-4). To write into a feature folder on purpose, set `E2E_SCREENSHOT_DIR` (see web/README.md).
 */
export const SCREENSHOTS = process.env.E2E_SCREENSHOT_DIR ?? path.resolve(import.meta.dirname, '../e2e-screenshots');
/** Where the screenshots of F-003 go (pass it to `shot`): the same rule as `SCREENSHOTS`. */
export const SCREENSHOTS_F003 = SCREENSHOTS;
/** Where the screenshots of F-004 go (billing.spec.ts): the same rule; collect them on purpose with E2E_SCREENSHOT_DIR. */
export const SCREENSHOTS_F004 = SCREENSHOTS;

/** Invented people of the test data (see seed-resident.sql and the set-up command in web/README.md). */
export const ADMIN = {
  mobile: '+91 90000 00101',
  digits: '919000000101',
  email: 'u9000000101@example.in',
  name: 'Asha Patil',
  society: 'Green Meadows Society',
};
export const RESIDENT = {
  mobile: '9000000102',
  digits: '919000000102',
  email: 'u9000000102@example.in',
  name: 'Ravi Kulkarni',
};

/**
 * The registered address of every person of the browser tests (F-025 AC-3.7): `u<10 digits>@example.in`. The seed files, the worlds and the
 * set-up command write it into the database; the application never makes an address from a number.
 */
export const emailOf = (mobileOrDigits: string) => `u${mobileOrDigits.replace(/\D/g, '').slice(-10)}@example.in`;

/**
 * Another address for a person, not confirmed; without the second value the usual one. A login code goes to the registered address and confirms it,
 * so a test that needs its own address sets it after the login and gives the usual one back at its end.
 */
export function setAddress(mobileOrDigits: string, address = emailOf(mobileOrDigits)) {
  const national = mobileOrDigits.replace(/\D/g, '').slice(-10);
  sql(
    `UPDATE person SET email = '${address}', email_confirmed_at = NULL, email_exempt = false WHERE mobile = '+91${national}'`,
  );
}

interface MailpitMessage {
  ID: string;
  Subject: string;
  Snippet: string;
}

/** The subject of the code mail in the three languages (`logincode.subject`): the same mailbox also gets bills, notices and other codes. */
const CODE_SUBJECTS = ['Your HSP login code', 'आपका HSP लॉगिन कोड', 'तुमचा HSP लॉगिन कोड'];

/** The login code mails at this address, the newest first. */
async function codeMailsTo(request: APIRequestContext, address: string): Promise<MailpitMessage[]> {
  const response = await request.get(`${MAILPIT}/api/v1/search`, { params: { query: `to:${address}`, limit: '200' } });
  expect(response.ok()).toBe(true);
  const mails = ((await response.json()) as { messages?: MailpitMessage[] }).messages ?? [];
  return mails.filter((m) => CODE_SUBJECTS.includes(m.Subject));
}

/** IDs of the mails for a number that exist now, so a NEW code can be told apart afterwards. */
export async function knownMailIds(request: APIRequestContext, digits: string): Promise<Set<string>> {
  return new Set((await codeMailsTo(request, emailOf(digits))).map((m) => m.ID));
}

/** Waits for a login code that arrived after `known` was taken and returns its six digits (AC-8.5, Q1). */
export async function newLoginCode(request: APIRequestContext, digits: string, known: Set<string>): Promise<string> {
  for (let i = 0; i < 40; i++) {
    const fresh = (await codeMailsTo(request, emailOf(digits))).find((m) => !known.has(m.ID));
    const code = fresh?.Snippet.match(/\b(\d{6})\b/)?.[1];
    if (code) return code;
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw new Error('No login code arrived in Mailpit');
}

interface FoundMail {
  ID: string;
  Subject: string;
}

/** Every mail at this address, the newest first. */
export async function mailsTo(request: APIRequestContext, address: string): Promise<FoundMail[]> {
  const response = await request.get(`${MAILPIT}/api/v1/search`, { params: { query: `to:${address}`, limit: '200' } });
  expect(response.ok()).toBe(true);
  return ((await response.json()) as { messages?: FoundMail[] }).messages ?? [];
}

/** Does something after which a code is mailed to this address, of whatever kind, and returns its six digits (F-025 US-8). */
export async function codeMailedBy(
  request: APIRequestContext,
  address: string,
  action: () => Promise<void>,
): Promise<string> {
  const known = new Set((await mailsTo(request, address)).map((m) => m.ID));
  await action();
  for (let i = 0; i < 60; i++) {
    for (const mail of (await mailsTo(request, address)).filter((m) => !known.has(m.ID))) {
      const body = (await (await request.get(`${MAILPIT}/api/v1/message/${mail.ID}`)).json()) as { Text: string };
      const code = body.Text.match(/(?<!\d)(\d{6})(?!\d)/)?.[1];
      if (code) return code;
    }
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw new Error('No code arrived in Mailpit');
}

/** Asks for a code on the login page and logs in with the code from Mailpit. Ends when the login page is left. */
export async function logInWithCode(page: Page, request: APIRequestContext, who: { mobile: string; digits: string }) {
  const known = await knownMailIds(request, who.digits);
  await page.getByLabel('Mobile number').fill(who.mobile);
  await page.getByRole('button', { name: 'Send code' }).click();
  await expect(page.getByTestId('code-sent-to')).toBeVisible();
  const code = await newLoginCode(request, who.digits, known);
  await page.getByLabel('Code', { exact: true }).fill(code);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page).not.toHaveURL(/\/login(\?|$)/);
}

/** A screenshot of the page as it is, at desktop width (1280) and at phone width (390), AC-8.6. */
export async function shot(page: Page, name: string, dir: string = SCREENSHOTS) {
  for (const [width, height] of [
    [1280, 800],
    [390, 844],
  ] as const) {
    await page.setViewportSize({ width, height });
    await page.waitForTimeout(150);
    await page.screenshot({ path: path.join(dir, `${name}-${width}.png`), fullPage: true });
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

/**
 * Every page of every test is watched: a content security policy violation, or any console error other than the
 * browser's own "Failed to load resource" line for an expected 401, fails the test (AC-8.1).
 */
export const test = base.extend<{ watch: string[] }>({
  watch: [
    async ({ context }, use) => {
      const problems: string[] = [];
      await context.addInitScript(() => {
        document.addEventListener('securitypolicyviolation', (e) => {
          console.error(
            `CSP-VIOLATION ${e.violatedDirective} ${e.blockedURI} ${e.sourceFile}:${e.lineNumber}:${e.columnNumber} ${e.sample}`,
          );
        });
      });
      const watchPage = (page: Page) => {
        page.on('console', (m) => {
          if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) problems.push(m.text());
        });
        page.on('pageerror', (e) => problems.push(`pageerror ${e.message}`));
      };
      context.on('page', watchPage);
      context.pages().forEach(watchPage);
      await use(problems);
      expect(problems, 'console errors and CSP violations').toEqual([]);
    },
    { auto: true },
  ],
});

export { expect };

/**
 * The first admin passes the welcome step if it is shown, and ends on the home page. The code limits are cleared first
 * (F-003/BUG-12: the one-code-a-minute rule after the spec before gave the next spec no code). Not for the specs that test
 * those limits: they use `logInWithCode` and clear when they decide to.
 */
export async function logInAsAdmin(page: Page, request: APIRequestContext) {
  clearLoginLimits();
  await page.goto('/login');
  await logInWithCode(page, request, ADMIN);
  const next = page.getByTestId('greeting').or(page.getByRole('button', { name: 'Continue' }));
  await expect(next).toBeVisible();
  if (await page.getByRole('button', { name: 'Continue' }).isVisible())
    await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page.getByTestId('greeting')).toBeVisible();
}

/** True when nothing makes the page wider than the window (no sideways scrolling), BUG-6. */
export async function fitsTheWidth(page: Page): Promise<boolean> {
  return page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
}

/** The tables of the page that must be moved sideways to see all of them, by what they show first (B-129). Expected: none. */
export async function tablesCutOff(page: Page): Promise<string[]> {
  return page
    .locator('[data-slot="table-container"]')
    .evaluateAll((all) =>
      all.filter((t) => t.scrollWidth > t.clientWidth + 1).map((t) => (t as HTMLElement).innerText.slice(0, 80)),
    );
}

/** The words inside these elements that are cut in two by the end of a line (B-087). Texts that are not shown and the entries of a selection field do not count. */
export function cutWords(where: Locator): Promise<string[]> {
  return where.evaluateAll((elements) =>
    elements.flatMap((element) => {
      const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
      const cut: string[] = [];
      while (walker.nextNode()) {
        const node = walker.currentNode as Text;
        if (/^(SCRIPT|STYLE|OPTION|NOSCRIPT)$/.test(node.parentElement!.tagName)) continue;
        for (const word of node.data.matchAll(/\S+/g)) {
          const range = document.createRange();
          range.setStart(node, word.index);
          range.setEnd(node, word.index + word[0].length);
          if (new Set([...range.getClientRects()].map((r) => Math.round(r.top))).size > 1) cut.push(word[0]);
        }
      }
      return cut;
    }),
  );
}

/** A new browser window logged in as this person (welcome step passed if shown); ends on the home page. */
export async function logIn(browser: Browser, request: APIRequestContext, who: { mobile: string; digits: string }) {
  const context = await browser.newContext({ baseURL: WEB });
  const page = await context.newPage();
  clearLoginLimits();
  await page.goto('/login');
  await logInWithCode(page, request, who);
  const next = page.getByTestId('greeting').or(page.getByRole('button', { name: 'Continue' }));
  await expect(next).toBeVisible();
  if (await page.getByRole('button', { name: 'Continue' }).isVisible())
    await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page.getByTestId('greeting')).toBeVisible();
  return page;
}

/** The person reads the app in this language from the next page on. */
export async function setLanguage(page: Page, mobile: string, code: string) {
  sql(`UPDATE person SET language = '${code}' WHERE mobile = '+91${mobile}'`);
  await page.evaluate((c) => window.localStorage.setItem('hsp.lang', c), code);
}

/** No raw text key, nothing wider than the window, a screenshot at 1280 and 390 px. */
export async function checkScreen(page: Page, name: string, rawKey: RegExp, dir: string = SCREENSHOTS) {
  await expect(page.locator('body')).not.toContainText(rawKey);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
    await expect.poll(() => fitsTheWidth(page), { message: `${name} fits ${width} px` }).toBe(true);
    await page.screenshot({ path: path.join(dir, `${name}-${width}.png`), fullPage: true });
  }
  await page.setViewportSize({ width: 1280, height: 800 });
}

type Texts = { [key: string]: string | Texts };
/** The text of a key as the app shows it in this language, for example `text('hi', 'common.cancel')`. */
export function text(code: string, key: string): string {
  const file = path.resolve(import.meta.dirname, `../../packages/shared/i18n/locales/${code}.json`);
  const found = key
    .split('.')
    .reduce<string | Texts | undefined>(
      (o, k) => (typeof o === 'object' ? o[k] : undefined),
      JSON.parse(readFileSync(file, 'utf8')) as Texts,
    );
  if (typeof found !== 'string') throw new Error(`no text ${key} in ${code}`);
  return found;
}

/**
 * F-025 AC-15.2: the page as it is now in en, hi and mr at 1280 and 390 px, with a check for raw text keys and sideways scrolling. The page is loaded
 * again for each language; `ready` brings it to the state to show (a form with its errors) and waits for it.
 */
export async function inEveryLanguage(
  page: Page,
  mobile: string,
  name: string,
  ready: (code: string) => Promise<void>,
) {
  for (const code of ['hi', 'mr', 'en']) {
    await setLanguage(page, mobile, code);
    await page.reload();
    await ready(code);
    await checkScreen(
      page,
      `${name}-${code}`,
      /\b(loginEmail|changeEmail|personEmail|invite|people|validation|errors|home|profile|import|households)\.[a-z]/i,
    );
  }
}

/** A JPEG made in the browser: grey, the left half dark, so a turn can be seen. */
export async function picture(page: Page, width: number, height: number): Promise<Buffer> {
  const base64 = await page.evaluate(
    ([w, h]) => {
      const c = document.createElement('canvas');
      c.width = w!;
      c.height = h!;
      const x = c.getContext('2d')!;
      x.fillStyle = '#eee';
      x.fillRect(0, 0, w!, h!);
      x.fillStyle = '#111';
      x.fillRect(0, 0, w! / 2, h!);
      return c.toDataURL('image/jpeg', 0.9).split(',')[1]!;
    },
    [width, height],
  );
  return Buffer.from(base64, 'base64');
}

/** A small PDF. */
export const PDF = Buffer.from(
  '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[]/Count 0>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n',
);
