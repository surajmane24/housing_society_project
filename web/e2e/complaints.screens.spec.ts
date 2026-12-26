import type { Page } from '@playwright/test';
import { act, cleanUp, DEEPA, FARID, FLAT, MEERA, open, problems, RAW, seedPeople } from './complaint-world';
import { checkScreen, expect, picture, setLanguage, test } from './support';

/**
 * F-009 AC-4.7, AC-16.8: every screen of complaints at 1280 and 390 px in English, Hindi and Marathi. Nothing scrolls sideways, no raw text key is
 * shown. The title is long and in Devanagari, one text has no place to break. Screenshots: `f009-*` (see `SCREENSHOTS` in support.ts).
 */
const LONG_TITLE = 'स्वयंपाकघरातील नळाखालून सतत पाणी गळत असून खालच्या मजल्यावरील घराच्या छतालाही ओल आली आहे कृपया लवकर पाहावे';
const UNBROKEN = 'https://example.test/' + 'x'.repeat(150);

test.beforeAll(seedPeople);
test.afterAll(cleanUp);

const flatOf = async (page: Page): Promise<string> => {
  await page.goto('/my-complaints/new');
  await page.locator('input[name=about][value=FLAT]').check();
  return page.locator('#complaint-flat').inputValue();
};

test('the screens of complaints fit at both widths in three languages', async ({ browser, request }) => {
  test.setTimeout(900_000);
  const meera = await open(browser, request, MEERA);
  const deepa = await open(browser, request, DEEPA);
  const farid = await open(browser, request, FARID);

  // the first complaint is raised by hand, with a photo; the others with the calls the screens use
  const flatId = await flatOf(meera);
  await meera.getByLabel('Category').selectOption('BUILDING_REPAIRS');
  await meera.getByLabel('Title').fill(LONG_TITLE);
  await meera.getByLabel('Description').fill(`It drips day and night.\n${UNBROKEN}`);
  await meera.getByLabel('Add photos').setInputFiles([
    { name: 'a.jpg', mimeType: 'image/jpeg', buffer: await picture(meera, 1200, 900) },
    { name: 'b.jpg', mimeType: 'image/jpeg', buffer: await picture(meera, 600, 900) },
  ]);
  await expect(meera.getByRole('button', { name: 'Remove Picture 2' })).toBeVisible();
  await meera.getByRole('button', { name: 'Send complaint' }).click();
  await expect(meera.getByTestId('complaint-status')).toBeVisible();
  const first = meera.url();
  const id = first.split('/').pop()!;

  const all = `/complaints/${id}`;
  await deepa.goto(first);
  await deepa.getByRole('button', { name: 'Assign', exact: true }).click();
  await deepa.getByRole('alertdialog').getByLabel('Person').selectOption({ label: FARID.name });
  await deepa.getByRole('alertdialog').getByRole('button', { name: 'Assign', exact: true }).click();
  await expect(deepa.getByTestId('complaint-assignee')).toContainText(FARID.name);
  await act(deepa, 'POST', `${all}/entries`, { kind: 'NOTE', text: `Call the plumber.\n${UNBROKEN}`, photoIds: [] });
  await act(deepa, 'POST', `${all}/entries`, { kind: 'REPLY', text: 'We come today at 5.', photoIds: [] });
  await act(meera, 'POST', `/my-complaints/${id}/comments`, { text: 'Thank you.\nPlease ring twice.', photoIds: [] });
  const second = await act(meera, 'POST', '/my-complaints', {
    category: 'COMMON_AMENITIES',
    about: 'COMMON_AREA',
    place: 'B wing lift, 3rd floor',
    title: 'The light is off',
    description: 'It is dark in the evening.',
  });
  const own = await act(farid, 'POST', '/my-complaints', {
    category: 'NOISE_NUISANCE',
    about: 'COMMON_AREA',
    title: 'Loud music at night',
    description: 'Every day after eleven.',
  });
  // the one of Farid is Resolved and his own; the second of Meera is closed and rated
  const ownNow = await await act(deepa, 'POST', `/complaints/${own.id}/resolve`, {
    stateVersion: 0,
    note: 'We spoke.',
  });
  expect(ownNow.id).toBe(own.id);
  const solved = await act(deepa, 'POST', `/complaints/${second.id}/resolve`, { stateVersion: 0, note: 'New bulb.' });
  await act(meera, 'POST', `/my-complaints/${second.id}/confirm`, {
    statusVersion: solved.statusVersion,
    rating: { stars: 4, text: 'Quick' },
  });

  for (const lang of ['en', 'hi', 'mr'] as const) {
    const check = (page: Page, name: string) => checkScreen(page, `f009-${name}-${lang}`, RAW);
    const pressLast = (page: Page, form: string) => page.locator(form).last().click();
    await setLanguage(meera, MEERA.mobile, lang);
    await setLanguage(deepa, DEEPA.mobile, lang);
    await setLanguage(farid, FARID.mobile, lang);

    await meera.goto('/my-complaints');
    await expect(meera.getByTestId('complaint-row')).toHaveCount(1);
    await expect(meera.getByTestId('complaint-row')).toContainText(LONG_TITLE);
    await check(meera, 's55-list');
    await meera.goto('/my-complaints/new');
    await expect(meera.getByTestId('emergency')).toBeVisible();
    await check(meera, 's56-form');
    await pressLast(meera, 'button[type=submit]');
    await expect(meera.locator('form [role=alert]').first()).toBeVisible();
    await meera.locator('input[name=about][value=COMMON_AREA]').check();
    await meera.locator('input[type=file]').setInputFiles([
      {
        name: 'a-very-long-name-of-a-file-that-does-not-fit-in-one-line.pdf',
        mimeType: 'application/pdf',
        buffer: Buffer.from('%PDF-1.4\n%%EOF'),
      },
    ]);
    await expect(meera.getByTestId('upload-items').getByRole('alert')).toBeVisible();
    await check(meera, 's56-form-errors');
    await meera.goto(`/complaints/${second.id}`);
    await expect(meera.getByTestId('complaint-rating')).toBeVisible();
    await check(meera, 's57-resident-closed');

    await deepa.goto('/complaints');
    await expect(deepa.getByRole('row')).toHaveCount(4);
    await expect(deepa.getByTestId('figure-rating')).toBeVisible();
    await check(deepa, 's58-all');
    await deepa.goto(first);
    await expect(deepa.locator('img[src^="data:image/jpeg"]')).toHaveCount(2, { timeout: 20_000 });
    await check(deepa, 's57-handler');
    const steps = deepa.getByTestId('handler-steps').getByRole('button');
    // Assign, Start work, Resolve, Work given to, Change category
    await expect(steps).toHaveCount(5);
    for (const [index, name] of [
      [0, 'assign'],
      [1, 'start'],
      [2, 'resolve'],
      [3, 'work'],
      [4, 'category'],
    ] as const) {
      await steps.nth(index).click();
      const dialog = deepa.getByRole('alertdialog');
      await expect(dialog).toBeVisible();
      if (name === 'assign') await expect(dialog.getByRole('combobox')).toBeEnabled();
      if (name === 'resolve') {
        await dialog.getByRole('button').last().click();
        await expect(dialog.getByRole('alert')).toBeVisible();
      }
      await check(deepa, `s57-dialog-${name}`);
      // every button of the dialog is inside it
      for (const width of [390, 1280]) {
        await deepa.setViewportSize({ width, height: 844 });
        expect(await dialog.evaluate((d) => d.scrollWidth <= d.clientWidth), `${name} at ${width}`).toBe(true);
      }
      await deepa.keyboard.press('Escape');
      await expect(dialog).toHaveCount(0);
    }
    await deepa.locator('input[name=entry-kind][value=REPLY]').check();
    await check(deepa, 's57-handler-reply');

    await farid.goto(`/complaints/${own.id}`);
    await expect(farid.getByTestId('own-complaint')).toBeVisible();
    await check(farid, 's57-handler-own');
    await farid.getByTestId('own-complaint').getByRole('button').first().click();
    await expect(farid.getByRole('alertdialog')).toBeVisible();
    await check(farid, 's57-dialog-confirm');
  }

  // Resolved: the question for the resident; last, because it changes the lists above
  await setLanguage(deepa, DEEPA.mobile, 'en');
  await deepa.goto(first);
  await deepa.getByRole('button', { name: 'Resolve' }).click();
  await deepa.getByRole('alertdialog').getByRole('textbox').fill('The pipe was changed.\nPlease look again tomorrow.');
  await deepa.getByRole('alertdialog').getByRole('button', { name: 'Resolve' }).click();
  await expect(deepa.getByTestId('complaint-status')).toHaveText('Resolved');
  for (const lang of ['en', 'hi', 'mr'] as const) {
    await setLanguage(meera, MEERA.mobile, lang);
    await meera.goto(first);
    await expect(meera.getByTestId('complaint-question')).toBeVisible();
    await expect(meera.locator('img[src^="data:image/jpeg"]')).toHaveCount(2, { timeout: 20_000 });
    await checkScreen(meera, `f009-s57-resident-resolved-${lang}`, RAW);
    await meera.getByTestId('resident-view').getByRole('button').nth(1).click();
    await expect(meera.getByRole('alertdialog')).toBeVisible();
    await checkScreen(meera, `f009-s57-dialog-not-solved-${lang}`, RAW);
  }
  expect(problems).toEqual([]);
  expect(flatId).toMatch(/-0{10}30$/);
  expect(FLAT).toBe('CW-101');
  for (const p of [meera, deepa, farid]) await p.context().close();
});
