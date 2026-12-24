import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';

describe('the text of a notice is never HTML and never a link on the phone (F-008 C-4, AC-9.2)', () => {
  it('no notice component uses HTML, a formatter or a link maker', () => {
    const files = readdirSync(__dirname).filter((f) => /\.tsx?$/.test(f) && !f.includes('.test.'));
    expect(files).toContain('NoticeText.tsx');
    const forbidden = /dangerouslySetInnerHTML|innerHTML|WebView|Linking|dataDetectorType|marked|markdown|DOMPurify/i;
    expect(files.filter((f) => forbidden.test(readFileSync(path.join(__dirname, f), 'utf8')))).toEqual([]);
  });
});
