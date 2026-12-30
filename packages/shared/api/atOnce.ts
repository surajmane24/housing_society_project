/** Runs so many of the given tasks at the same moment; the others wait in the order they came. A failed task makes room like any other. */
export function atMostAtOnce(most: number): <T>(task: () => Promise<T>) => Promise<T> {
  let running = 0;
  const waiting: (() => void)[] = [];
  return async (task) => {
    if (running >= most) await new Promise<void>((start) => waiting.push(start));
    else running += 1;
    try {
      return await task();
    } finally {
      // the place goes straight to the next one, so nobody can come in between
      const next = waiting.shift();
      if (next) next();
      else running -= 1;
    }
  };
}

/**
 * Pictures that one tab or one phone loads at the same moment (B-107, AC-B107.5). A complaint with many comments shows many. The server gives one person 8
 * downloads at a time (`hsp.limits.file-transfers.downloads-at-a-time`), so two tabs fit; `atOnce.test.ts` compares the two figures.
 */
export const PICTURES_AT_ONCE = 4;
export const loadPicture = atMostAtOnce(PICTURES_AT_ONCE);
