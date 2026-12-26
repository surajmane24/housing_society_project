import {
  ask,
  cleanUp,
  DEEPA,
  FLAT,
  inDialog,
  MEERA,
  open,
  problems,
  SANJAY,
  seedPeople,
  watchPage,
} from './complaint-world';
import { clearLoginLimits, sql } from './db';
import { API, expect, logInWithCode, picture, test, WEB } from './support';

/**
 * F-009 AC-16.10 in the real browser: a resident raises a complaint with a photo, a Committee member assigns it to himself, answers and resolves it,
 * the resident confirms and rates it, and the second owner of the same flat sees nothing of it. The title is a payload: it is shown as the characters
 * that were typed (AC-2.5), and any dialog of the browser fails the test.
 */
const TITLE = '<img src=x onerror=alert(1)> tap <script>alert(2)</script>';
const TEXT = 'It drips.\n**Since** Sunday: [see](http://example.test) https://example.test =1+1';
const NOTE = 'Internal: he was angry on the phone';
const REPLY = 'We come <b>today</b> at 5';

test.beforeAll(seedPeople);
test.afterAll(cleanUp);

test('a complaint with a photo: raised, assigned, answered, resolved, confirmed and rated; the co-owner sees nothing', async ({
  browser,
  request,
}) => {
  test.setTimeout(600_000);
  const hosts = new Set<string>();
  const meera = await open(browser, request, MEERA, hosts);
  const sanjay = await open(browser, request, SANJAY, hosts);
  const deepa = await open(browser, request, DEEPA, hosts);

  // the resident raises it
  await meera.getByRole('link', { name: 'My complaints' }).first().click();
  await expect(meera.getByTestId('list-empty')).toHaveText('You have not raised a complaint yet');
  await meera.getByRole('link', { name: 'Raise a complaint' }).click();
  await expect(meera.getByTestId('who-reads')).toContainText(' can read this complaint and see your name and flat.');
  await meera.getByLabel('Category').selectOption('WATER_PLUMBING');
  await meera.getByLabel('My flat').check();
  await expect(meera.getByLabel('Flat', { exact: true })).toHaveText(FLAT);
  await meera.getByLabel('Title').fill(TITLE);
  await meera.getByLabel('Description').fill(TEXT);
  const photos = meera.getByTestId('upload-items').getByRole('listitem');
  await meera
    .getByLabel('Add photos')
    .setInputFiles([{ name: 'bill.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4\n%%EOF') }]);
  await expect(photos).toContainText('Only photos (JPEG or PNG) can be attached to a complaint.');
  await meera
    .getByLabel('Add photos')
    .setInputFiles([{ name: 'IMG_1.jpg', mimeType: 'image/jpeg', buffer: await picture(meera, 3000, 2000) }]);
  await expect(photos).toContainText(['bill.pdf', 'Picture 1']);
  await expect(meera.getByText('Uploading…')).toHaveCount(0);
  await meera.getByRole('button', { name: 'Send complaint' }).click();
  await expect(photos.first()).toContainText('This file was not uploaded. Remove it or choose it again.');
  expect(sql('SELECT count(*) FROM complaint')).toBe('0');
  await meera.getByRole('button', { name: 'Remove bill.pdf' }).click();
  await meera.getByRole('button', { name: 'Send complaint' }).dblclick();
  await expect(meera.getByTestId('complaint-status')).toHaveText('Open');
  expect(sql('SELECT count(*) FROM complaint')).toBe('1');
  const address = meera.url();
  const id = address.split('/').pop()!;
  const number = `C-${sql('SELECT number FROM complaint')}`;

  // as the characters that were typed
  await expect(meera.getByTestId('complaint-title')).toHaveText(`${number} ${TITLE}`);
  await expect(meera.getByTestId('complaint-description')).toHaveText(TEXT);
  await expect(meera.getByTestId('complaint-description').locator('*')).toHaveCount(0);
  const image = meera.getByRole('img', { name: 'Photo 1 of the complaint' });
  await expect(image).toHaveAttribute('src', /^data:image\/jpeg;base64,/, { timeout: 20_000 });
  // the browser made it smaller before it was sent (AC-3.4)
  expect(await image.evaluate((i: HTMLImageElement) => [i.naturalWidth, i.naturalHeight])).toEqual([2000, 1333]);
  const photoId = sql('SELECT id FROM complaint_photo');

  // the second owner of the same flat: nothing in the list, nothing for the address, nothing for the photo (AC-5.3)
  await sanjay.goto('/my-complaints');
  await expect(sanjay.getByTestId('list-empty')).toHaveText('You have not raised a complaint yet');
  await sanjay.goto(address);
  await expect(sanjay.getByTestId('complaint-gone')).toHaveText('This is no longer available');
  expect((await ask(sanjay, 'GET', `/my-complaints/${id}`)).status()).toBe(404);
  expect((await ask(sanjay, 'GET', `/my-complaints/${id}/photos/${photoId}`)).status()).toBe(404);
  expect((await ask(sanjay, 'GET', `/complaints/${id}`)).status()).toBe(403);
  expect((await ask(meera, 'GET', `/my-complaints/${id}`)).status()).toBe(200);
  await sanjay.goto('/complaints');
  await expect(sanjay.getByTestId('forbidden')).toBeVisible();

  // the Committee member: the list, assign to himself, start, a note, a reply, resolve
  await deepa.getByRole('link', { name: 'All complaints' }).first().click();
  await expect(deepa.getByTestId('figure-open')).toHaveText('1');
  await deepa.getByRole('link', { name: new RegExp(`^${number} `) }).click();
  await expect(deepa.getByTestId('complaint-raiser')).toContainText(`${MEERA.name}${FLAT} (Owner)`);
  await deepa.getByRole('button', { name: 'Assign', exact: true }).click();
  await inDialog(deepa, 'Assign to me');
  await expect(deepa.getByTestId('complaint-assignee')).toContainText(DEEPA.name);
  await deepa.getByRole('button', { name: 'Start work' }).click();
  await inDialog(deepa, 'Start work');
  await expect(deepa.getByTestId('complaint-status')).toHaveText('In progress');
  await expect(deepa.getByLabel('Internal note', { exact: true })).toBeChecked();
  await deepa.getByLabel('Text of the internal note').fill(NOTE);
  await deepa.getByRole('button', { name: 'Save note' }).click();
  await expect(deepa.getByText('The internal note was saved.')).toBeVisible();
  await deepa.getByLabel('Reply to the resident').check();
  await deepa.getByLabel('Text for the resident').fill(REPLY);
  await deepa.getByRole('button', { name: 'Send to the resident' }).click();
  await expect(deepa.getByText('Your reply was sent to the resident.')).toBeVisible();
  await deepa.getByRole('button', { name: 'Resolve' }).click();
  await deepa.getByRole('alertdialog').getByRole('textbox').fill('The tap was changed.');
  await inDialog(deepa, 'Resolve');
  await expect(deepa.getByTestId('complaint-status')).toHaveText('Resolved');
  await expect(deepa.getByTestId('complaint-solve-by')).toContainText('(met)');

  // "Open" from the Inbox leads the resident to it, and opening marks the items Read (AC-4.8)
  await expect(async () => {
    await meera.goto('/notifications');
    await meera
      .getByRole('link', { name: new RegExp(`Complaint ${number}: marked as solved`) })
      .click({ timeout: 3_000 });
  }).toPass({ timeout: 60_000 });
  await meera.getByRole('link', { name: 'Open', exact: true }).click();
  await expect(meera).toHaveURL(address);
  await expect(meera.getByTestId('complaint-question')).toContainText('Is it solved?');
  await expect(meera.getByTestId('complaint-history')).toContainText(REPLY);
  // "Committee", never a name, never the note: neither on the page nor in the answer of the server (AC-4.4)
  await expect(meera.locator('main')).not.toContainText(DEEPA.name);
  await expect(meera.locator('main')).not.toContainText('angry');
  const answer = await (await ask(meera, 'GET', `/my-complaints/${id}`)).text();
  expect(answer).toContain('We come');
  expect(answer).not.toMatch(/Deepa|angry|assignee|solveBy|noteCount|stateVersion/);
  await expect
    .poll(() =>
      sql(
        `SELECT count(*) FROM inbox_item i JOIN society_member m ON m.id = i.recipient_member_id
           JOIN person p ON p.id = m.person_id WHERE p.mobile = '+91${MEERA.mobile}' AND i.type LIKE 'COMPLAINT_%' AND i.read_at IS NULL`,
      ),
    )
    .toBe('0');

  // she confirms and rates
  await meera.getByRole('button', { name: 'Yes, it is solved' }).click();
  await meera.getByRole('alertdialog').getByRole('radio', { name: '4 stars' }).check({ force: true });
  await meera.getByRole('alertdialog').getByRole('textbox').fill('Quick, thanks');
  await inDialog(meera, 'Yes, it is solved');
  await expect(meera.getByTestId('complaint-status')).toHaveText('Closed (confirmed by the resident)');
  await expect(meera.getByTestId('complaint-rating')).toContainText('4 of 5 stars');
  await expect(meera.getByRole('button', { name: 'Send comment' })).toHaveCount(0);
  await deepa.goto('/complaints');
  await expect(deepa.getByTestId('figure-rating')).toHaveText('Average rating of the last 90 days: 4.0 (1 rating)');
  await deepa.goto(address);
  await expect(deepa.getByTestId('complaint-rating')).toContainText('Quick, thanks');
  await expect(deepa.getByLabel('Reply to the resident')).toBeDisabled();

  // logged out: the login first, then the complaint (AC-4.8)
  const later = await (await browser.newContext({ baseURL: WEB })).newPage();
  watchPage(later, hosts);
  clearLoginLimits();
  await later.goto(address);
  await expect(later).toHaveURL(new RegExp(`/login\\?next=%2Fcomplaints%2F${id}$`));
  await logInWithCode(later, request, MEERA);
  await expect(later).toHaveURL(address);
  await expect(later.getByTestId('complaint-title')).toHaveText(`${number} ${TITLE}`);

  expect(problems).toEqual([]);
  expect([...hosts].sort()).toEqual([new URL(WEB).origin, new URL(API).origin].sort());
  for (const p of [meera, sanjay, deepa, later]) await p.context().close();
});
