import { readdirSync, statSync } from 'node:fs';
import path from 'node:path';

export const APP_ROOT = path.resolve(__dirname, '../..');

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const full = path.join(dir, name);
    if (statSync(full).isDirectory()) return name === 'node_modules' ? [] : sourceFiles(full);
    return /\.(ts|tsx)$/.test(name) && !/\.test\./.test(name) ? [full] : [];
  });
}

/** Every file of the app (`src` and `app`) without the tests, for a rule about what the app must not use. */
export const appSources = (): string[] => ['src', 'app'].flatMap((dir) => sourceFiles(path.join(APP_ROOT, dir)));
