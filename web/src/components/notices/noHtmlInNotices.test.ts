import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it, vi } from 'vitest';
import { metadata } from '@/app/layout';

vi.mock('next/font/google', () => ({
  Noto_Sans: () => ({ variable: '' }),
  Noto_Sans_Devanagari: () => ({ variable: '' }),
}));

describe('the text of a notice is never HTML and never a link (F-008 C-4, AC-9.2)', () => {
  const dir = import.meta.dirname;
  const files = readdirSync(dir).filter((f) => /\.tsx?$/.test(f) && !f.includes('.test.'));

  it('no notice component uses HTML, a formatter or a link maker', () => {
    expect(files).toContain('NoticeText.tsx');
    const forbidden = /dangerouslySetInnerHTML|innerHTML|WebView|Linking|dataDetectorType|marked|markdown|DOMPurify/i;
    expect(files.filter((f) => forbidden.test(readFileSync(path.join(dir, f), 'utf8')))).toEqual([]);
  });

  it('a phone browser does not turn typed numbers and addresses into links', () => {
    expect(metadata.formatDetection).toEqual({ telephone: false, email: false, address: false });
  });
});
