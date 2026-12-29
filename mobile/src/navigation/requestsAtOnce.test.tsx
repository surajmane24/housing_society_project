import { readFileSync } from 'node:fs';
import path from 'node:path';
import { act } from '@testing-library/react-native';
import { renderRouter } from 'expo-router/testing-library';
import { fakeServer, json, ME } from '@/test/server';

const APP_DIR = path.resolve(__dirname, '../../app');
/** Every permission of the server, so no part of a screen is left out. */
const everything = [
  ...readFileSync(
    path.resolve(__dirname, '../../../backend/src/main/java/com/hsp/common/security/Permission.java'),
    'utf8',
  ).matchAll(/^\s+([A-Z][A-Z_]+)[,;]?\s*$/gm),
].map((m) => m[1]!);
const ID = '00000000-0000-4000-8000-0000000000aa';
jest.setTimeout(60000);
jest.mock('expo-secure-store', () => ({
  WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'x',
  getItemAsync: async () => 'r1',
  setItemAsync: async () => undefined,
  deleteItemAsync: async () => undefined,
}));

/**
 * AC-B120.7 for the phone: the screens with the most queries, for a person with every role. Each answer is held until the screen asks for nothing more, so all it
 * asks is counted as one moment. The web app is counted in the browser with the real server (`web/e2e/many-tabs.spec.ts`).
 */
it.each(['/dashboard', '/bills', '/flats', `/flats/${ID}`, '/complaints', `/complaints/${ID}`, '/my-dues', '/profile'])(
  '%s asks for at most 15 things at the same moment',
  async (url) => {
    const held: (() => void)[] = [];
    const s = fakeServer({
      'POST /api/v1/auth/refresh': () =>
        json({ accessToken: 'a', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r2' }),
      'GET /api/v1/me': () => json({ ...ME, flatLabels: ['A-302'], permissions: everything }),
    });
    global.fetch = (async (r: Request) => {
      if (!/\/(auth\/refresh|me)$/.test(new URL(r.url).pathname)) await new Promise<void>((go) => held.push(go));
      return s.fetch(r);
    }) as typeof fetch;
    await renderRouter(APP_DIR, { initialUrl: url });
    // the router of the tests stops the clock: it goes on in small steps until nothing more is asked
    for (let step = 0, quiet = 0; step < 200 && quiet < 20; step++) {
      const before = held.length;
      await act(async () => {
        await jest.advanceTimersByTimeAsync(20);
      });
      quiet = held.length > 0 && held.length === before ? quiet + 1 : 0;
    }
    const most = held.length + 1; // with "who am I", which comes first here and again after a minute
    if (process.env.SHOW_FIGURES) process.stdout.write(`FIGURE ${url} ${most}\n`);
    expect(most).toBeGreaterThan(1);
    expect(most).toBeLessThanOrEqual(15);
    await act(async () => held.forEach((go) => go()));
  },
);
