import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from './client';
import { ApiError } from './errors';
import {
  downloadImportTemplate,
  exportFlats,
  fileNameFrom,
  importFileProblem,
  previewImport,
  runImport,
} from './files';

const xlsx = (body = 'x') =>
  new Response(body, {
    status: 200,
    headers: {
      'content-type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      'content-disposition': 'attachment; filename="flats-2026-12-16.xlsx"',
    },
  });

function setup(handler: (r: Request) => Promise<Response>) {
  const fetch = vi.fn(handler);
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  return { client, fetch };
}

describe('files (AC-11.1, AC-11.2, AC-12.1)', () => {
  it('the browser refuses a wrong name, an empty file and a file over 5 MB before sending it', () => {
    expect(importFileProblem({ name: 'a.xlsx', size: 10 })).toBeNull();
    expect(importFileProblem({ name: 'a.XLSX', size: 10 })).toBeNull();
    expect(importFileProblem({ name: 'a.xls', size: 10 })).toBe('notXlsx');
    expect(importFileProblem({ name: 'a.csv', size: 10 })).toBe('notXlsx');
    expect(importFileProblem({ name: 'a.xlsx', size: 0 })).toBe('empty');
    expect(importFileProblem({ name: 'a.xlsx', size: 5 * 1024 * 1024 + 1 })).toBe('tooLarge');
    expect(importFileProblem({ name: 'a.xlsx', size: 5 * 1024 * 1024 })).toBeNull();
  });

  it('the file name comes from the header and cannot contain a path', () => {
    expect(fileNameFrom('attachment; filename="x.xlsx"', 'f')).toBe('x.xlsx');
    expect(fileNameFrom('attachment; filename="..\\..\\evil.xlsx"', 'f')).toBe('.._.._evil.xlsx');
    expect(fileNameFrom(null, 'f')).toBe('f');
  });

  it('downloads the template as a file with the name of the server', async () => {
    const s = setup(async () => xlsx());
    const file = await downloadImportTemplate(s.client);
    expect(file.fileName).toBe('flats-2026-12-16.xlsx');
    expect(file.blob.size).toBe(1);
    expect(new URL(s.fetch.mock.calls[0]![0].url).pathname).toBe('/api/v1/flat-imports/template');
  });

  it('sends the file as multipart for the check and the import (with the hash)', async () => {
    const seen: { path: string; query: string; type: string | null; form: FormData }[] = [];
    const s = setup(async (r) => {
      seen.push({
        path: new URL(r.url).pathname,
        query: new URL(r.url).search,
        type: r.headers.get('content-type'),
        form: await r.formData(),
      });
      return new Response(JSON.stringify({ fileHash: 'abc' }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      });
    });
    const file = new File(['data'], 'flats.xlsx');
    await previewImport(s.client, file);
    await runImport(s.client, file, 'abc');
    expect(seen[0]!.path).toBe('/api/v1/flat-imports/preview');
    expect(seen[0]!.type).toMatch(/^multipart\/form-data; boundary=/);
    expect((seen[0]!.form.get('file') as File).name).toBe('flats.xlsx');
    expect(seen[1]!.path).toBe('/api/v1/flat-imports');
    expect(seen[1]!.query).toBe('?fileHash=abc');
  });

  it('a file with errors on import is an ApiError with the preview in the details', async () => {
    const s = setup(
      async () =>
        new Response(JSON.stringify({ code: 'IMPORT_HAS_ERRORS', detail: 'x', preview: { errorCount: 2 } }), {
          status: 422,
          headers: { 'content-type': 'application/problem+json' },
        }),
    );
    const error = await runImport(s.client, new File(['d'], 'f.xlsx'), 'h').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).code).toBe('IMPORT_HAS_ERRORS');
    expect((error as ApiError).details.preview).toEqual({ errorCount: 2 });
  });

  it('the export sends only the filters that are set', async () => {
    const s = setup(async () => xlsx());
    await exportFlats(s.client, { search: 'Oscar', wingId: '', type: 'SHOP' });
    const url = new URL(s.fetch.mock.calls[0]![0].url);
    expect(url.pathname).toBe('/api/v1/flats/export');
    expect(url.search).toBe('?search=Oscar&type=SHOP');
  });
});
