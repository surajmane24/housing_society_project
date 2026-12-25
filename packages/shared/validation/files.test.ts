import { describe, expect, it } from 'vitest';
import { EXPENSE_FILE_LIMITS } from './expenses';
import { acceptOf, DOCUMENT_FILE_LIMITS, fileChoiceProblem, fileKindOf } from './files';

const bytes = (...parts: (string | number[])[]) =>
  Uint8Array.from(parts.flatMap((p) => (typeof p === 'string' ? Array.from(p, (c) => c.charCodeAt(0)) : p)));
const JPEG = bytes([0xff, 0xd8, 0xff, 0xe0]);
const PNG = bytes([0x89], 'PNG', [0x0d, 0x0a, 0x1a, 0x0a]);
const none = new Uint8Array();
const MB = 1024 * 1024;

describe('fileKindOf: the content decides, as in the backend FileSniffer (AC-2.2)', () => {
  it('knows JPEG, PNG and PDF', () => {
    expect(fileKindOf(JPEG, none)).toBe('JPEG');
    expect(fileKindOf(PNG, none)).toBe('PNG');
    expect(fileKindOf(bytes('%PDF-1.7'), bytes('xref\n%%EOF\n'))).toBe('PDF');
    expect(fileKindOf(bytes('%PDF-2.0'), bytes('%%EOF'))).toBe('PDF');
  });
  it.each([
    ['a PDF that was cut off', bytes('%PDF-1.7'), bytes('xref')],
    ['another PDF version', bytes('%PDF-3.0'), bytes('%%EOF')],
    ['a PDF that does not start at the first byte', bytes(' %PDF-1.'), bytes('%%EOF')],
    ['HTML', bytes('<html><b'), none],
    ['SVG', bytes('<svg xml'), none],
    ['GIF', bytes('GIF89a..'), none],
    ['HEIC', bytes([0, 0, 0, 24], 'ftyp'), none],
    ['a short file', bytes([0xff, 0xd8]), none],
  ])('refuses %s', (_, head, tail) => {
    expect(fileKindOf(head, tail)).toBeNull();
  });
});

it('acceptOf names the kinds for the chooser', () => {
  expect(acceptOf(DOCUMENT_FILE_LIMITS)).toBe('image/jpeg,image/png,application/pdf');
});

describe('fileChoiceProblem', () => {
  const problem = (size: number, head: Uint8Array, tail = none) =>
    fileChoiceProblem({ size, head, tail }, EXPENSE_FILE_LIMITS);
  it('refuses an empty file, another type and a PDF over 5 MB; a large photo is made smaller first', () => {
    expect(problem(0, none)).toBe('EMPTY');
    expect(problem(10, bytes('PK\u0003\u0004'))).toBe('TYPE');
    expect(problem(5 * MB, bytes('%PDF-1.7'), bytes('%%EOF'))).toBeNull();
    expect(problem(5 * MB + 1, bytes('%PDF-1.7'), bytes('%%EOF'))).toBe('TOO_LARGE');
    expect(problem(9 * MB, JPEG)).toBeNull();
  });
  it('refuses a kind the feature does not take', () => {
    expect(fileChoiceProblem({ size: 10, head: PNG, tail: none }, { ...EXPENSE_FILE_LIMITS, kinds: ['PDF'] })).toBe(
      'TYPE',
    );
  });
});
