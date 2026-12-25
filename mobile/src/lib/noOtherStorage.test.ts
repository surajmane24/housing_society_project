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

  it('only two files use the file system, only in the cache folder, and both delete what they wrote; never a token', () => {
    const users = files.filter((f) => readFileSync(f, 'utf8').includes("'expo-file-system'"));
    // F-005: a downloaded PDF to share it. F-009 AC-3.7: deletes the copies of photos and reads their bytes for the upload
    expect(users.map((f) => path.basename(f)).sort()).toEqual(['photoCache.ts', 'saveOrShareFile.ts']);
    for (const user of users) {
      const source = readFileSync(user, 'utf8');
      expect(source).toContain('Paths.cache');
      expect(source).not.toContain('Paths.document');
      // B-041: what was made is deleted again
      expect(source).toMatch(/(target|file|folder)\.delete\(\)/);
    }
    const photos = readFileSync(
      users.find((f) => f.endsWith('photoCache.ts'))!,
      'utf8',
    );
    expect(photos).not.toMatch(/\.(write|create|copy|move)\(/);
  });

  it('a photo is never saved to the gallery of the phone (F-009 AC-3.7)', () => {
    expect(files.filter((f) => /expo-media-library|CameraRoll/.test(readFileSync(f, 'utf8')))).toEqual([]);
  });

  it('expo-secure-store is imported in exactly one file', () => {
    const users = files.filter((f) => readFileSync(f, 'utf8').includes("'expo-secure-store'"));
    expect(users.map((f) => path.basename(f))).toEqual(['secureTokenStore.ts']);
  });
});
