import { safeFileName, saveOrShareFile } from './saveOrShareFile';

const mockWrite = jest.fn(async () => undefined);
const mockCreate = jest.fn();
jest.mock('expo-file-system', () => ({
  Paths: { cache: 'file:///cache' },
  File: class {
    exists = false;
    uri: string;
    constructor(dir: string, name: string) {
      this.uri = `${dir}/${name}`;
    }
    create = mockCreate;
    delete = jest.fn();
    write = mockWrite;
  },
}));
const mockAvailable = jest.fn(async () => true);
const mockShareAsync = jest.fn(async () => undefined);
jest.mock('expo-sharing', () => ({
  isAvailableAsync: () => mockAvailable(),
  shareAsync: (...a: unknown[]) => (mockShareAsync as (...x: unknown[]) => unknown)(...a),
}));

describe('saveOrShareFile', () => {
  it('keeps only safe characters in the file name', () => {
    expect(safeFileName('Receipt-R-2026-27-000001.pdf')).toBe('Receipt-R-2026-27-000001.pdf');
    expect(safeFileName('../../etc/pass wd.pdf')).toBe('_.._etc_pass_wd.pdf'); // no folder separator is left
    expect(safeFileName('')).toBe('file.pdf');
  });

  it('writes the bytes to the cache and opens the share sheet', async () => {
    const ok = await saveOrShareFile({ blob: new Blob(['%PDF-1.7']), fileName: 'Receipt-1.pdf' });
    expect(ok).toBe(true);
    expect(mockWrite).toHaveBeenCalledTimes(1);
    expect(mockShareAsync).toHaveBeenCalledWith(
      'file:///cache/Receipt-1.pdf',
      expect.objectContaining({ mimeType: 'application/pdf' }),
    );
  });

  it('says false when the phone has no share sheet', async () => {
    mockAvailable.mockResolvedValueOnce(false);
    expect(await saveOrShareFile({ blob: new Blob(['x']), fileName: 'a.pdf' })).toBe(false);
  });
});
