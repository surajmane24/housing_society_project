import { normaliseLineBreaks, stripSpaces, textLength } from '@hsp/shared';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/** F-008 trap 12: the phone app strips, counts and breaks lines like the server; the same file as the Java test TextRulesTest. */
describe('text rules in the phone app', () => {
  const data = JSON.parse(
    readFileSync(join(__dirname, '../../../packages/shared/test-fixtures/text-spaces.json'), 'utf8'),
  ) as {
    spaces: string[];
    notSpaces: string[];
    strip: { input: string; output: string }[];
    length: { input: string; length: number }[];
    lines: { input: string; output: string }[];
  };
  const char = (name: string) => String.fromCodePoint(parseInt(name.slice(2), 16));

  it('knows the same spaces', () => {
    expect(data.spaces).toHaveLength(25);
    for (const name of data.spaces) expect([name, stripSpaces(`${char(name)}x${char(name)}`)]).toEqual([name, 'x']);
    for (const name of data.notSpaces) {
      const text = `${char(name)}x${char(name)}`;
      expect([name, stripSpaces(text)]).toEqual([name, text]);
    }
  });
  it('gives the shared answers', () => {
    for (const c of data.strip) expect(stripSpaces(c.input)).toBe(c.output);
    for (const c of data.length) expect(textLength(c.input)).toBe(c.length);
    for (const c of data.lines) expect(normaliseLineBreaks(c.input)).toBe(c.output);
  });
});
