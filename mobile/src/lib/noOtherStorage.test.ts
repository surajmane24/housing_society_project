import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const full = path.join(dir, name);
    if (statSync(full).isDirectory()) return name === 'node_modules' ? [] : sourceFiles(full);
    return /\.(ts|tsx)$/.test(name) && !/\.test\./.test(name) ? [full] : [];
  });
}

describe('nothing is written to ordinary storage (AC-2.8)', () => {
  const root = path.resolve(__dirname, '../..');
  const files = [...sourceFiles(path.join(root, 'src')), ...sourceFiles(path.join(root, 'app'))];

  it('the app code does not use AsyncStorage, MMKV, localStorage or SQLite, and only one file uses the file system', () => {
    expect(files.length).toBeGreaterThan(10);
    const offenders = files.filter((f) =>
      /AsyncStorage|react-native-mmkv|localStorage|sessionStorage|expo-sqlite/.test(readFileSync(f, 'utf8')),
    );
    expect(offenders).toEqual([]);
  });

  it('only saveOrShareFile.ts uses the file system: it writes a downloaded PDF to the cache folder to share it (F-005), never a token', () => {
    const users = files.filter((f) => readFileSync(f, 'utf8').includes("'expo-file-system'"));
    expect(users.map((f) => path.basename(f))).toEqual(['saveOrShareFile.ts']);
    const source = readFileSync(users[0]!, 'utf8');
    expect(source).toContain('Paths.cache');
    expect(source).not.toContain('Paths.document');
    // B-041: what was shared is deleted again
    expect(source).toContain('target.delete()');
  });

  it('expo-secure-store is imported in exactly one file', () => {
    const users = files.filter((f) => readFileSync(f, 'utf8').includes("'expo-secure-store'"));
    expect(users.map((f) => path.basename(f))).toEqual(['secureTokenStore.ts']);
  });
});
