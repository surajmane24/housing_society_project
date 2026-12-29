import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { ImportFlatsScreen } from './ImportFlatsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_IMPORT'] };
const counts = {
  newWings: 1,
  newFlats: 2,
  unchangedFlats: 0,
  newPeople: 3,
  linksToExistingPeople: 0,
  newLinks: 3,
  unchangedLinks: 0,
};
const preview = (extra: Record<string, unknown> = {}) => ({
  fileName: 'flats.xlsx',
  fileHash: 'h1',
  ignoredSheets: [],
  counts,
  errorCount: 0,
  warningCount: 0,
  errors: [],
  warnings: [],
  canImport: true,
  ...extra,
});
const withErrors = preview({
  errorCount: 2,
  canImport: false,
  errors: [
    {
      sheet: 'Flats',
      row: 3,
      column: 'Share certificate number',
      messageKey: 'import.errors.invalidText',
      params: { value: '=1+1' },
    },
    { sheet: 'Residents', row: 5, column: 'Mobile', messageKey: 'import.errors.mobile', params: { value: '123' } },
  ],
});
const xlsx = (name = 'flats.xlsx') => new File(['data'], name, { type: 'application/octet-stream' });
const download = () =>
  new Response('x', { status: 200, headers: { 'content-disposition': 'attachment; filename="e.xlsx"' } });

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:x');
  URL.revokeObjectURL = vi.fn();
});

describe('import screen (S-17, AC-11.1 to 11.4)', () => {
  it('checks the file when it is chosen, shows every error with sheet, row and column in words, and keeps Import away', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () => json(withErrors),
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx());
    expect(await screen.findByText('Errors (2)')).toBeInTheDocument();
    expect(
      screen.getByText(/must not contain control characters and must start with a letter or digit: =1\+1/),
    ).toBeInTheDocument();
    expect(screen.getByText(/This is not an Indian mobile number: 123/)).toBeInTheDocument();
    expect(screen.getByText('Share certificate number')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Download the file with the errors' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Import' })).not.toBeInTheDocument();
  });

  it('refuses a wrong file type in the browser without calling the server', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin) });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx('flats.csv'), { applyAccept: false });
    expect(await screen.findByText(/Only a file of type \.xlsx/)).toBeInTheDocument();
    expect(s.fetch).not.toHaveBeenCalledWith(expect.objectContaining({ url: expect.stringContaining('flat-imports') }));
  });

  /** B-022 (AC-B022.2) */
  it('shows no name of a file that the server refused, and shows the next one', async () => {
    let refused = true;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () =>
        refused
          ? json({ code: 'IMPORT_FILE_INVALID', status: 422, detail: 'x', reason: 'NOT_XLSX' }, 422)
          : json(preview()),
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx('fake.xlsx'));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.queryByText(/Chosen file/)).not.toBeInTheDocument();
    expect(screen.queryByText(/fake\.xlsx/)).not.toBeInTheDocument();
    refused = false;
    await userEvent.upload(screen.getByLabelText(/Excel file/), xlsx('good.xlsx'));
    expect(await screen.findByText('Chosen file: good.xlsx')).toBeInTheDocument();
  });

  it('downloads the file with the errors and the template', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () => json(withErrors),
      'POST /api/v1/flat-imports/error-file': () => download(),
      'GET /api/v1/flat-imports/template': () => download(),
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Download the template' }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalledTimes(1));
    await userEvent.upload(screen.getByLabelText(/Excel file/), xlsx());
    await userEvent.click(await screen.findByRole('button', { name: 'Download the file with the errors' }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalledTimes(2));
  });

  it('imports a clean file with the hash of the check and shows the result with a link to the flats', async () => {
    let query = '';
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () =>
        json(
          preview({
            warningCount: 1,
            warnings: [
              {
                sheet: 'Residents',
                row: 4,
                column: 'Name',
                messageKey: 'import.warnings.nameDiffers',
                params: { name: 'Asha' },
              },
            ],
          }),
        ),
      'POST /api/v1/flat-imports': (r) => {
        query = new URL(r.url).search;
        return json({ counts, durationMs: 1500 });
      },
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx());
    expect(await screen.findByText('The file has no errors.')).toBeInTheDocument();
    expect(screen.getByText('This number belongs to Asha in HSP. The name in HSP is kept.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Import' }));
    expect(await screen.findByText('The import is done.')).toBeInTheDocument();
    expect(query).toBe('?fileHash=h1');
    expect(screen.getByText('Added 2 flats, 3 new people and 3 links to flats in 1.5 seconds.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to the flats' })).toHaveAttribute('href', '/flats');
  });

  it('shows the errors the server finds when it checks the file again, and says nothing was saved', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () => json(preview()),
      'POST /api/v1/flat-imports': () =>
        json({ code: 'IMPORT_HAS_ERRORS', status: 422, detail: 'x', preview: withErrors }, 422),
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx());
    await userEvent.click(await screen.findByRole('button', { name: 'Import' }));
    expect(await screen.findByText('Errors (2)')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Nothing was saved.');
  });

  it('says so when an import is running already', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/flat-imports/preview': () => json(preview()),
      'POST /api/v1/flat-imports': () => json({ code: 'IMPORT_RUNNING', status: 409, detail: 'x' }, 409),
    });
    renderApp(<ImportFlatsScreen />, { fetch: s.fetch });
    await userEvent.upload(await screen.findByLabelText(/Excel file/), xlsx());
    await userEvent.click(await screen.findByRole('button', { name: 'Import' }));
    expect(await screen.findByText(/An import is running for your society/)).toBeInTheDocument();
  });
});
