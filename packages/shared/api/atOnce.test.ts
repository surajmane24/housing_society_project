import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { atMostAtOnce, PICTURES_AT_ONCE } from './atOnce';

const settle = () => new Promise((r) => setTimeout(r, 0));

describe('atMostAtOnce', () => {
  it('runs so many at once and the rest in order, also after a failure', async () => {
    const run = atMostAtOnce(2);
    const started: number[] = [];
    const ends: ((ok: boolean) => void)[] = [];
    const all = [0, 1, 2, 3, 4].map((i) =>
      run(
        () =>
          new Promise<number>((resolve, reject) => {
            started.push(i);
            ends[i] = (ok) => (ok ? resolve(i) : reject(new Error('broken')));
          }),
      ).catch(() => -1),
    );
    await settle();
    expect(started).toEqual([0, 1]);
    ends[1]!(false);
    await settle();
    expect(started).toEqual([0, 1, 2]);
    ends[0]!(true);
    ends[2]!(true);
    await settle();
    expect(started).toEqual([0, 1, 2, 3, 4]);
    ends[3]!(true);
    ends[4]!(true);
    expect(await Promise.all(all)).toEqual([0, -1, 2, 3, 4]);
    // all places are free again
    void run(() => new Promise(() => started.push(5)));
    void run(() => new Promise(() => started.push(6)));
    void run(() => new Promise(() => started.push(7)));
    await settle();
    expect(started.slice(5)).toEqual([5, 6]);
  });
});

describe('files of one person (AC-B107.5)', () => {
  const yaml = readFileSync(new URL('../../../backend/src/main/resources/application.yml', import.meta.url), 'utf8');
  const figure = (name: string) => Number(new RegExp(`${name}: \\$\\{\\w+:(\\d+)\\}`).exec(yaml)?.[1]);

  it('two tabs that load pictures stay within what the server allows', () => {
    expect(figure('downloads-at-a-time')).toBeGreaterThanOrEqual(2 * PICTURES_AT_ONCE);
  });

  it('a form uploads one file after the other, so three forms fit', () => {
    expect(figure('uploads-at-a-time')).toBe(3);
  });
});
