import { createI18n } from '@hsp/shared/i18n';
import { ApiError } from '@hsp/shared/api';
import { EXPENSE_FILE_LIMITS } from '@hsp/shared/validation';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { I18nextProvider } from 'react-i18next';
import { describe, expect, it, vi } from 'vitest';
import { FileUploadList } from '@/components/files/FileUploadList';
import { useFileUploads } from '@/components/files/useFileUploads';
import { FileUpload } from './FileUpload';

const PDF = '%PDF-1.7\n%%EOF';
const pdf = (name = 'Ramesh salary Dec.pdf') => new File([PDF], name, { type: 'application/pdf' });
const jpeg = (name = 'photo.jpg') => new File([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4])], name);

function Form({ upload, discard, initial }: Partial<Parameters<typeof useFileUploads>[0]>) {
  const files = useFileUploads({
    limits: EXPENSE_FILE_LIMITS,
    upload: upload ?? (async () => ({ id: 'x', kind: 'PDF' })),
    discard: discard ?? (async () => undefined),
    ...(initial ? { initial } : {}),
  });
  return (
    <I18nextProvider i18n={createI18n('en')}>
      <FileUploadList
        saveRefused={files.saveRefused}
        label="Bill files"
        accept="application/pdf"
        limits={EXPENSE_FILE_LIMITS}
        items={files.items}
        onAdd={files.add}
        onRemove={files.remove}
      />
      <output data-testid="ids">{files.busy ? 'busy' : files.fileIds.join(',')}</output>
    </I18nextProvider>
  );
}
// the browser's `accept` filter is not what protects the form, so the tests go around it
const user = () => userEvent.setup({ applyAccept: false });
const items = () => within(screen.getByTestId('upload-items')).getAllByRole('listitem');
const counter = () => {
  let n = 0;
  return vi.fn(async () => ({ id: `f${++n}`, kind: 'PDF' as const }));
};

describe('FileUpload with one file (as the import uses it)', () => {
  it('gives the chosen file, or null', async () => {
    const onSelect = vi.fn();
    render(<FileUpload label="File" accept=".xlsx" file={null} onSelect={onSelect} />);
    await user().upload(screen.getByLabelText('File'), pdf());
    expect(onSelect).toHaveBeenCalledWith(expect.objectContaining({ name: 'Ramesh salary Dec.pdf' }));
    expect(screen.getByLabelText('File')).not.toHaveAttribute('multiple');
  });
});

describe('several files (F-007 AC-2.1, 2.2, 2.5)', () => {
  it('uploads each file at once and shows a mark without the name of the device', async () => {
    const upload = counter();
    render(<Form upload={upload} />);
    await user().upload(screen.getByLabelText('Bill files'), [pdf(), pdf()]);
    await waitFor(() => expect(screen.getByTestId('ids')).toHaveTextContent('f1,f2'));
    expect(items().map((i) => i.textContent)).toEqual(['PDFPDF 1×', 'PDFPDF 2×']);
    expect(document.body).not.toHaveTextContent('Ramesh');
  });

  it('shows "Uploading…" and is busy until the server answered', async () => {
    let answer: (f: { id: string; kind: 'PDF' }) => void = () => undefined;
    render(<Form upload={() => new Promise((resolve) => (answer = resolve))} />);
    await user().upload(screen.getByLabelText('Bill files'), pdf());
    expect(await screen.findByText('Uploading…')).toBeInTheDocument();
    expect(screen.getByTestId('ids')).toHaveTextContent('busy');
    await waitFor(() => expect(screen.getByText('PDF 1')).toBeInTheDocument());
    answer({ id: 'late', kind: 'PDF' });
    await waitFor(() => expect(screen.getByTestId('ids')).toHaveTextContent('late'));
  });

  it('a sixth file, an empty one and another content are refused with their reason and never sent', async () => {
    const upload = counter();
    render(<Form upload={upload} />);
    await user().upload(screen.getByLabelText('Bill files'), [
      new File([], 'empty.pdf'),
      new File(['<html></html>'], 'bill.jpg', { type: 'image/jpeg' }),
    ]);
    expect(await screen.findByText('This file is empty.')).toBeInTheDocument();
    expect(await screen.findByText('Only JPEG, PNG or PDF files are accepted.')).toBeInTheDocument();
    expect(screen.getByText('bill.jpg')).toBeInTheDocument();
    expect(upload).not.toHaveBeenCalled();

    await user().upload(screen.getByLabelText('Bill files'), [pdf(), pdf(), pdf(), pdf(), pdf(), pdf('sixth.pdf')]);
    expect(await screen.findByText('At most 5 files can be attached.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByTestId('ids')).toHaveTextContent('f1,f2,f3,f4,f5'));
    expect(upload).toHaveBeenCalledTimes(5);
    // B-068: the earlier refusals are still there, each with its reason
    expect(screen.getByText('This file is empty.')).toBeInTheDocument();
    expect(items().map((i) => i.querySelector('p')!.textContent)).toEqual([
      'empty.pdf',
      'bill.jpg',
      'PDF 1',
      'PDF 2',
      'PDF 3',
      'PDF 4',
      'PDF 5',
      'sixth.pdf',
    ]);
  });

  it.each([
    ['UNREADABLE', /This picture cannot be read/],
    ['TOOK_TOO_LONG', 'Reading this picture took too long. Please try again.'],
  ])('a photo the browser cannot make smaller is sent; the reason of the server is shown: %s', async (reason, text) => {
    const upload = vi.fn(async () => {
      throw new ApiError({
        status: 422,
        code: 'FILE_REFUSED',
        message: 'x',
        details: { reason },
      });
    });
    render(<Form upload={upload} />);
    await user().upload(screen.getByLabelText('Bill files'), jpeg());
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(upload).toHaveBeenCalledTimes(1);
    expect(screen.getByTestId('ids')).toHaveTextContent('');
  });

  it('"Remove" takes back an own upload, but only leaves out a file of the saved record', async () => {
    const discard = vi.fn(async () => undefined);
    render(<Form upload={counter()} discard={discard} initial={[{ id: 'old', kind: 'PDF' }]} />);
    await user().upload(screen.getByLabelText('Bill files'), pdf());
    await waitFor(() => expect(screen.getByTestId('ids')).toHaveTextContent('old,f1'));
    await user().click(screen.getByRole('button', { name: 'Remove PDF 1' }));
    expect(screen.getByTestId('ids')).toHaveTextContent('f1');
    expect(discard).not.toHaveBeenCalled();
    await user().click(screen.getByRole('button', { name: 'Remove PDF 1' }));
    expect(discard).toHaveBeenCalledWith('f1');
    expect(screen.getByTestId('ids')).toBeEmptyDOMElement();
  });

  it('a file that is removed while it is on its way is taken back when it arrives', async () => {
    let answer: (f: { id: string; kind: 'PDF' }) => void = () => undefined;
    const upload = vi.fn(() => new Promise<{ id: string; kind: 'PDF' }>((resolve) => (answer = resolve)));
    const discard = vi.fn(async () => undefined);
    render(<Form upload={upload} discard={discard} />);
    await user().upload(screen.getByLabelText('Bill files'), pdf());
    await waitFor(() => expect(upload).toHaveBeenCalled());
    await user().click(screen.getByRole('button', { name: /Remove/ }));
    answer({ id: 'late', kind: 'PDF' });
    await waitFor(() => expect(discard).toHaveBeenCalledWith('late'));
    expect(screen.getByTestId('ids')).toBeEmptyDOMElement();
  });
});
