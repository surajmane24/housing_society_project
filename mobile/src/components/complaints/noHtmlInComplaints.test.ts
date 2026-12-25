import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';

describe('a text of a complaint is never HTML and never a link on the phone (F-009 AC-2.5, AC-16.7)', () => {
  it('no component uses HTML, a formatter or a link maker', () => {
    const files = [__dirname, path.join(__dirname, '..', 'text')].flatMap((folder) =>
      readdirSync(folder)
        .filter((f) => /\.tsx?$/.test(f) && !f.includes('.test.'))
        .map((f) => path.join(folder, f)),
    );
    expect(files.map((f) => path.basename(f))).toContain('PlainText.tsx');
    const forbidden = /dangerouslySetInnerHTML|innerHTML|WebView|Linking|dataDetectorType|marked\b|markdown|DOMPurify/i;
    expect(files.filter((f) => forbidden.test(readFileSync(f, 'utf8')))).toEqual([]);
  });
});
