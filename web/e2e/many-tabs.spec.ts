import type { Page } from '@playwright/test';
import { act, cleanUp, DEEPA, FLAT, MEERA, open, problems, seedPeople } from './complaint-world';
import { API, expect, picture, test } from './support';

/**
 * B-120, D-46 (AC-B120.7) with the real server: the busiest screens, how many requests a tab has at the same moment, and two tabs and a narrow window of one
 * person that load together. Nobody reads "too many requests".
 */
const MOST = 15;
/** The addresses the server counts as files, with places of their own. */
const FILE = /\/(files|photos)\/[^/]+$/;

test.beforeAll(seedPeople);
test.afterAll(cleanUp);

interface Counted {
  most: number;
  mostFiles: number;
  refused: string[];
}

/** Counts the requests of a tab to the server that are open at the same moment. */
function count(page: Page): Counted {
  const seen: Counted = { most: 0, mostFiles: 0, refused: [] };
  const running = { ordinary: new Set<unknown>(), files: new Set<unknown>() };
  const kind = (url: string) => (FILE.test(new URL(url).pathname) ? running.files : running.ordinary);
  page.on('request', (r) => {
    if (!r.url().startsWith(API) || r.method() === 'OPTIONS') return;
    kind(r.url()).add(r);
    seen.most = Math.max(seen.most, running.ordinary.size);
    seen.mostFiles = Math.max(seen.mostFiles, running.files.size);
  });
  const end = (r: { url(): string }) => {
    running.ordinary.delete(r);
    running.files.delete(r);
  };
  page.on('requestfinished', end);
  page.on('requestfailed', end);
  page.on('response', (r) => {
    if (r.status() === 429) seen.refused.push(r.url());
  });
  return seen;
}

async function photo(page: Page, token: string): Promise<string> {
  const answer = await page.request.post(`${API}/api/v1/complaint-photos`, {
    headers: { Authorization: token },
    multipart: { file: { name: 'a.jpg', mimeType: 'image/jpeg', buffer: await picture(page, 300, 200) } },
  });
  expect(answer.ok(), await answer.text()).toBe(true);
  return ((await answer.json()) as { id: string }).id;
}

test('two tabs and a narrow window that load together are all answered', async ({ browser, request }) => {
  test.setTimeout(300_000);
  let token = '';
  const meera = await open(browser, request, MEERA);
  meera.on('request', (r) => {
    token = r.headers().authorization ?? token;
  });
  await meera.reload();
  await expect(meera.getByTestId('greeting')).toBeVisible();

  // a complaint with more pictures than one person may download at the same moment
  const photos = async (n: number) => {
    const ids: string[] = [];
    for (let i = 0; i < n; i++) ids.push(await photo(meera, token));
    return ids;
  };
  await meera.goto('/my-complaints/new');
  await meera.locator('input[name=about][value=FLAT]').check();
  const flatId = await meera.locator('#complaint-flat').inputValue();
  const complaint = await act(meera, 'POST', '/my-complaints', {
    category: 'BUILDING_REPAIRS',
    about: 'FLAT',
    flatId,
    title: `The wall of ${FLAT} is wet`,
    description: 'Since the last rain.',
    photoIds: await photos(3),
  });
  for (let i = 0; i < 4; i++)
    await act(meera, 'POST', `/my-complaints/${complaint.id}/comments`, {
      text: `Part ${i}`,
      photoIds: await photos(2),
    });

  const deepa = await open(browser, request, DEEPA);
  const tabs = [deepa, await deepa.context().newPage(), await deepa.context().newPage()];
  await tabs[2]!.setViewportSize({ width: 390, height: 800 });
  const counts = tabs.map(count);
  const heading = (page: Page) => expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible();
  for (const path of [
    '/dashboard',
    '/bills',
    '/flats',
    '/notices/all',
    '/expenses',
    '/complaints',
    `/complaints/${complaint.id}`,
  ]) {
    await Promise.all(tabs.map((page) => page.goto(path)));
    await Promise.all(tabs.map(heading));
    await Promise.all(tabs.map((page) => page.waitForLoadState('networkidle')));
  }
  for (const page of tabs) {
    // a stored picture is a part of the page once it has come
    await expect(page.locator('img[src^="data:image"]')).toHaveCount(11);
    await expect(page.getByText('Too many')).toHaveCount(0);
  }
  console.log(`requests at the same moment: ${JSON.stringify(counts)}`);
  for (const seen of counts) {
    expect(seen.refused).toEqual([]);
    expect(seen.most).toBeLessThanOrEqual(MOST);
    expect(seen.mostFiles).toBeLessThanOrEqual(4);
  }
  expect(counts.reduce((sum, seen) => sum + seen.most, 0)).toBeLessThanOrEqual(50);
  expect(problems).toEqual([]);
});
