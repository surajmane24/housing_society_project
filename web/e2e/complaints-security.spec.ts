import { act, ask, cleanUp, DEEPA, MEERA, open, problems, seedPeople } from './complaint-world';
import { expect, test } from './support';

/**
 * F-009, the security tester: a script in every free text of a complaint, read by the other side. The title and the description are in the first flow
 * (`complaints.spec.ts`); here are the texts that a resident sends to the committee and the committee to a resident or to each other.
 */
test.beforeAll(() => {
  seedPeople();
  problems.length = 0;
});
test.afterAll(cleanUp);

const hostile = (name: string) => `${name} <img src=x onerror=alert(1)><script>alert(2)</script>`;

test('a script in every free text is shown as its characters, to the resident and to the committee', async ({
  browser,
  request,
}) => {
  const meera = await open(browser, request, MEERA);
  const deepa = await open(browser, request, DEEPA);
  const raised = await act(meera, 'POST', '/my-complaints', {
    category: 'LIFT',
    about: 'COMMON_AREA',
    place: hostile('place'),
    title: hostile('title'),
    description: hostile('description'),
    photoIds: [],
  });
  const mine = `/my-complaints/${raised.id}`;
  const all = `/complaints/${raised.id}`;
  await act(meera, 'POST', `${mine}/comments`, { text: hostile('comment'), photoIds: [] });
  await act(deepa, 'POST', `${all}/entries`, { kind: 'REPLY', text: hostile('reply'), photoIds: [] });
  let now = await act(deepa, 'POST', `${all}/entries`, { kind: 'NOTE', text: hostile('note'), photoIds: [] });
  now = await act(deepa, 'PUT', `${all}/work-given-to`, { stateVersion: now.stateVersion, text: hostile('work') });
  now = await act(deepa, 'POST', `${all}/resolve`, { stateVersion: now.stateVersion, note: hostile('resolution') });
  now = await act(deepa, 'POST', `${all}/reopen`, { stateVersion: now.stateVersion, reason: hostile('reopened') });
  now = await act(deepa, 'POST', `${all}/resolve`, { stateVersion: now.stateVersion, note: 'Repaired again' });
  await act(meera, 'POST', `${mine}/not-solved`, { statusVersion: now.statusVersion, reason: hostile('unsolved') });
  const view = (await (await ask(deepa, 'GET', all)).json()) as { stateVersion: number };
  now = await act(deepa, 'POST', `${all}/resolve`, { stateVersion: view.stateVersion, note: 'Repaired for good' });
  await act(meera, 'POST', `${mine}/confirm`, {
    statusVersion: now.statusVersion,
    rating: { stars: 2, text: hostile('rating') },
  });
  await act(deepa, 'POST', `${all}/removals`, { target: 'DESCRIPTION', reason: hostile('removal') });

  const both = ['place', 'title', 'comment', 'reply', 'resolution', 'reopened', 'unsolved', 'rating'];
  for (const [page, texts] of [
    [meera, both],
    [deepa, [...both, 'note', 'work', 'removal']],
  ] as const) {
    await page.goto(all);
    const main = page.locator('main');
    await expect(page.getByTestId('complaint-status')).toHaveText('Closed (confirmed by the resident)');
    for (const name of texts) await expect(main, name).toContainText(hostile(name));
    await expect(main.locator('img, script')).toHaveCount(0);
  }
  // nothing that only the committee reads
  await expect(meera.locator('main')).not.toContainText(/note <img|work <img|removal <img/);

  // both lists
  await meera.goto('/my-complaints');
  await meera.getByLabel('Show').selectOption({ label: 'All' });
  await expect(meera.locator('main')).toContainText(hostile('title'));
  await deepa.goto('/complaints');
  await expect(deepa.locator('main')).toContainText(hostile('title'));
  for (const page of [meera, deepa]) await expect(page.locator('main').locator('img, script')).toHaveCount(0);
  expect(problems).toEqual([]);
});
