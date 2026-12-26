import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';

describe('a text of a complaint is never HTML and never a link (F-009 AC-2.5, AC-10.7, AC-16.7)', () => {
  const dir = import.meta.dirname;
  const files = [dir, path.join(dir, '..', 'text')].flatMap((folder) =>
    readdirSync(folder)
      .filter((f) => /\.tsx?$/.test(f) && !f.includes('.test.'))
      .map((f) => path.join(folder, f)),
  );
  const using = (pattern: RegExp) =>
    files.filter((f) => pattern.test(readFileSync(f, 'utf8'))).map((f) => path.basename(f));

  it('no component uses HTML, a formatter or a link maker', () => {
    expect(files.map((f) => path.basename(f))).toContain('PlainText.tsx');
    expect(
      using(/dangerouslySetInnerHTML|innerHTML|WebView|Linking|dataDetectorType|marked\b|markdown|DOMPurify/i),
    ).toEqual([]);
  });

  it('there is no export and no print of complaints (AC-6.10)', () => {
    expect(using(/csv|xlsx|window\.print|export(Button|File|All)/i)).toEqual([]);
  });
});
