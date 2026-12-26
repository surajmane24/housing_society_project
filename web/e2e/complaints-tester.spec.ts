import { act, ask, cleanUp, DEEPA, FARID, inDialog, MEERA, open, problems, seedPeople } from './complaint-world';
import { sql } from './db';
import { expect, test } from './support';

/** F-009, the tester's paths beside AC-16.10: what the first flow does not press. */
test.beforeEach(() => {
  seedPeople();
  problems.length = 0;
});
test.afterAll(cleanUp);

const FORM = { category: 'LIFT', about: 'COMMON_AREA', title: 'The lift stops', photoIds: [] };

test('a handler who raised it himself: his internal note is gone when he only reads as the resident (AC-4.4, 5.9)', async ({
  browser,
  request,
}) => {
  const farid = await open(browser, request, FARID);
  const { id } = await act(farid, 'POST', '/my-complaints', { ...FORM, description: 'It stops on the second floor.' });
  await farid.goto(`/complaints/${id}`);
  await expect(farid.getByTestId('own-complaint')).toBeVisible();
  await farid.getByLabel('Text of the internal note').fill('The old contractor is to blame');
  await farid.getByRole('button', { name: 'Save note' }).click();
  await expect(farid.getByTestId('complaint-history')).toContainText('The old contractor is to blame');
  expect(await (await ask(farid, 'GET', `/my-complaints/${id}`)).text()).not.toMatch(/contractor|NOTE/);

  sql(
    `UPDATE society_member SET roles = ARRAY['OWNER']::varchar[] WHERE id = (SELECT raised_by_member_id FROM complaint)`,
  );
  await farid.reload();
  await expect(farid.getByTestId('complaint-status')).toHaveText('Open');
  await expect(farid.getByTestId('handler-view')).toHaveCount(0);
  await expect(farid.getByTestId('complaint-history')).toBeVisible();
  await expect(farid.locator('main')).not.toContainText(/contractor|Internal note/);
  expect((await ask(farid, 'GET', `/complaints/${id}`)).status()).toBe(403);
  expect(problems).toEqual([]);
  await farid.context().close();
});

test('not solved, a text taken away, and a page that is out of date (AC-8.7, 9.3, 11.2)', async ({
  browser,
  request,
}) => {
  const meera = await open(browser, request, MEERA);
  const deepa = await open(browser, request, DEEPA);
  const { id } = await act(meera, 'POST', '/my-complaints', { ...FORM, description: 'Call Ravi, he knows the lift.' });
  const started = await act(deepa, 'POST', `/complaints/${id}/start`, { stateVersion: 0 });
  await act(deepa, 'POST', `/complaints/${id}/resolve`, { stateVersion: started.stateVersion, note: 'A new belt' });

  // the resident says no, with a reason that the committee reads
  await meera.goto(`/complaints/${id}`);
  await meera.getByRole('button', { name: 'No, it is not solved' }).click();
  await meera.getByRole('alertdialog').getByRole('textbox').fill('It stopped again today');
  await inDialog(meera, 'No, it is not solved');
  await expect(meera.getByTestId('complaint-status')).toHaveText('In progress');
  await expect(meera.locator('main')).toContainText('Reopened 1 time');
  await deepa.goto(`/complaints/${id}`);
  await expect(deepa.getByTestId('complaint-history')).toContainText('It stopped again today');

  // the committee takes the description away: both read that it is gone, nobody reads it
  await deepa.getByRole('button', { name: /^Remove.*description/ }).click();
  await deepa.getByRole('alertdialog').getByRole('textbox').fill('Names a person');
  await inDialog(deepa, 'Remove');
  await expect(deepa.locator('main')).toContainText(/Removed by the committee on/);
  await expect(deepa.locator('main')).not.toContainText('Ravi');
  await meera.reload();
  await expect(meera.locator('main')).toContainText(/Removed by the committee on/);
  await expect(meera.locator('main')).not.toContainText(/Ravi|Names a person/);

  // the committee's page is old: the step is refused, the text stays, nothing is changed
  await expect(deepa.getByTestId('complaint-status')).toHaveText('In progress');
  await deepa.getByRole('button', { name: 'Resolve' }).click();
  const note = deepa.getByRole('alertdialog').getByRole('textbox');
  await note.fill('The second belt');
  const { statusVersion } = (await (await ask(meera, 'GET', `/my-complaints/${id}`)).json()) as {
    statusVersion: number;
  };
  await act(meera, 'POST', `/my-complaints/${id}/withdraw`, { statusVersion });
  await inDialog(deepa, 'Resolve');
  await expect(deepa.getByRole('alertdialog')).toContainText('The status is now: Closed (withdrawn by the resident).');
  await expect(note).toHaveValue('The second belt');
  expect(sql(`SELECT status || ' ' || closed_how FROM complaint`)).toBe('CLOSED WITHDRAWN');
  expect(problems).toEqual([]);
  for (const p of [meera, deepa]) await p.context().close();
});
