import { renderHook } from '@testing-library/react-native';
import { clearSharedFiles, safeFileName, saveOrShareFile, useSharedFilesCleanup } from './saveOrShareFile';

/** What is on the phone: path to content (base64), and the folders. */
const mockDisk = new Map<string, string>();
const mockFolders = new Set<string>();
jest.mock('expo-file-system', () => {
  class Directory {
    uri: string;
    constructor(dir: string, name: string) {
      this.uri = `${dir}/${name}`;
    }
    get exists() {
      return mockFolders.has(this.uri);
    }
    create() {
      mockFolders.add(this.uri);
    }
    delete() {
      mockFolders.delete(this.uri);
      for (const path of [...mockDisk.keys()]) if (path.startsWith(`${this.uri}/`)) mockDisk.delete(path);
    }
  }
  class File {
    uri: string;
    constructor(dir: Directory, name: string) {
      this.uri = `${dir.uri}/${name}`;
    }
    get exists() {
      return mockDisk.has(this.uri);
    }
    create() {
      if (mockDisk.has(this.uri)) throw new Error('exists already');
      mockDisk.set(this.uri, '');
    }
    delete() {
      mockDisk.delete(this.uri);
    }
    async write(content: string, options: { encoding: string }) {
      await Promise.resolve(); // the phone writes in the background
      if (options.encoding !== 'base64') throw new Error('not base64');
      mockDisk.set(this.uri, content);
    }
  }
  return { Paths: { cache: 'file:///cache' }, Directory, File };
});
const mockAvailable = jest.fn(async () => true);
const mockShareAsync = jest.fn(async (...a: unknown[]) => void a);
jest.mock('expo-sharing', () => ({
  isAvailableAsync: () => mockAvailable(),
  shareAsync: (...a: unknown[]) => mockShareAsync(...a),
}));

const RECEIPT = 'file:///cache/shared-files/Receipt-1.pdf';
const receipt = () => ({ blob: new Blob(['%PDF-1.7']), fileName: 'Receipt-1.pdf' });

beforeEach(() => {
  mockDisk.clear();
  mockFolders.clear();
  mockShareAsync.mockReset();
});

describe('saveOrShareFile', () => {
  it('keeps only safe characters in the file name', () => {
    expect(safeFileName('Receipt-R-2026-27-000001.pdf')).toBe('Receipt-R-2026-27-000001.pdf');
    expect(safeFileName('../../etc/pass wd.pdf')).toBe('_.._etc_pass_wd.pdf'); // no folder separator is left
    expect(safeFileName('')).toBe('file.pdf');
  });

  it('writes the bytes to the cache, opens the share sheet and deletes the copy (B-041)', async () => {
    let during: string | undefined;
    mockShareAsync.mockImplementation(async () => void (during = mockDisk.get(RECEIPT)));
    expect(await saveOrShareFile(receipt())).toBe(true);
    expect(atob(during!)).toBe('%PDF-1.7');
    expect(mockShareAsync).toHaveBeenCalledWith(RECEIPT, { mimeType: 'application/pdf', UTI: 'com.adobe.pdf' });
    expect(mockDisk.size).toBe(0);
  });

  it('names the type of a picture', async () => {
    await saveOrShareFile({ blob: new Blob(['x']), fileName: 'expense-1.jpg' }, 'JPEG');
    expect(mockShareAsync.mock.calls[0]![1]).toEqual({ mimeType: 'image/jpeg', UTI: 'public.jpeg' });
  });

  it('deletes the copy after a failed share too, and replaces one that was left', async () => {
    mockDisk.set(RECEIPT, 'left');
    mockShareAsync.mockRejectedValue(new Error('no'));
    await expect(saveOrShareFile(receipt())).rejects.toThrow('no');
    expect(mockDisk.size).toBe(0);
  });

  it('reads the blob of React Native, which has no arrayBuffer', async () => {
    const original = globalThis.FileReader;
    globalThis.FileReader = class {
      result = '';
      onload = () => undefined;
      readAsDataURL() {
        this.result = 'data:application/pdf;base64,aGk=';
        this.onload();
      }
    } as never;
    let during: string | undefined;
    mockShareAsync.mockImplementation(async () => void (during = mockDisk.get(RECEIPT)));
    try {
      await saveOrShareFile({ blob: { size: 2 } as Blob, fileName: 'Receipt-1.pdf' });
    } finally {
      globalThis.FileReader = original;
    }
    expect(during).toBe('aGk=');
  });

  it('says false when the phone has no share sheet, and writes nothing', async () => {
    mockAvailable.mockResolvedValueOnce(false);
    expect(await saveOrShareFile(receipt())).toBe(false);
    expect(mockDisk.size + mockFolders.size).toBe(0);
  });
});

describe('the folder of shared files is emptied', () => {
  const leave = () => {
    mockFolders.add('file:///cache/shared-files');
    mockDisk.set(RECEIPT, 'left');
  };

  it('at the start of the app and at every end of the session, not while the person is logged in', async () => {
    leave();
    const { rerender } = await renderHook(({ status }: { status: string }) => useSharedFilesCleanup(status), {
      initialProps: { status: 'starting' },
    });
    expect(mockDisk.size).toBe(0);
    leave();
    await rerender({ status: 'signedIn' });
    expect(mockDisk.size).toBe(1);
    await rerender({ status: 'signedOut' });
    expect(mockDisk.size).toBe(0);
  });

  it('does nothing without a folder', () => {
    expect(() => clearSharedFiles()).not.toThrow();
  });
});
