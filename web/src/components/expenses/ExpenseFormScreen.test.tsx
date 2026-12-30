import { todayIst } from '@hsp/shared/format';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp, router } from '@/test/renderApp';
import { admin, EXPENSE_ID, expenseDetails } from './expenseTestData';
import { ExpenseFormScreen } from './ExpenseFormScreen';

const CREATE = 'POST /api/v1/expenses';
const UPLOAD = 'POST /api/v1/expense-files';
const ONE = `/api/v1/expenses/${EXPENSE_ID}`;
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
const server = (routes: Routes = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    [CREATE]: () => json({ ...expenseDetails(), id: EXPENSE_ID }, 201),
    [UPLOAD]: () => json({ id: 'file-1', kind: 'PDF', sizeBytes: 14 }, 201),
    ...routes,
  });
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls.flatMap(([r]) => r.headers.get('Idempotency-Key') ?? []);
const save = () => userEvent.click(screen.getByRole('button', { name: 'Save' }));
const type = async (label: string, value: string) => {
  await userEvent.clear(screen.getByLabelText(label));
  await userEvent.type(screen.getByLabelText(label), value);
};
const fill = async () => {
  await userEvent.selectOptions(screen.getByLabelText('Category'), 'Water');
  await type('Paid to', ' Tanker ');
  await type('Amount (₹)', '1250.5');
};
const pdf = new File(['%PDF-1.7\n%%EOF'], 'Ramesh salary Dec.pdf', { type: 'application/pdf' });

describe('new expense (S-46; F-007 US-1)', () => {
  it('opens with today and nothing else', () => {
    renderApp(<ExpenseFormScreen />, { fetch: server().fetch });
    expect(screen.getByLabelText('Expense date')).toHaveValue(todayIst());
    for (const label of ['Category', 'Paid to', 'Amount (₹)', 'Description (optional)', 'Bill number (optional)'])
      expect(screen.getByLabelText(label)).toHaveValue('');
    expect(screen.getByLabelText('Payment mode (optional)')).toHaveValue('');
    expect(screen.getByLabelText('Reference (optional)')).toHaveValue('');
    expect(screen.getByText('Do not type phone numbers, PAN or bank details here.')).toBeInTheDocument();
  });

  it.each([
    ['new', undefined, true],
    ['new', undefined, false],
    ['change', EXPENSE_ID, true],
  ])('%s expense says whether a second person must approve (AC-1.1; approval %s %s)', async (_, id, on) => {
    const s = server({
      'GET /api/v1/expense-settings': () => json({ approvalRequired: on, version: 1, approvers: 2 }),
      [`GET ${ONE}`]: () => json(expenseDetails()),
    });
    renderApp(<ExpenseFormScreen {...(id ? { id } : {})} />, { fetch: s.fetch });
    await waitFor(() => expect(s.count('GET /api/v1/expense-settings')).toBe(1));
    if (on)
      expect(
        await screen.findByText('This expense will wait for approval by another Admin or Treasurer.'),
      ).toBeInTheDocument();
    else expect(screen.queryByTestId('will-wait')).not.toBeInTheDocument();
  });

  it('shows all errors at once at their fields and sends nothing (AC-1.4)', async () => {
    const s = server();
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    fireEvent.change(screen.getByLabelText('Expense date'), { target: { value: '2020-01-01' } });
    await type('Amount (₹)', '1e3');
    await save();
    expect(await screen.findAllByText('This field is required')).toHaveLength(2);
    expect(screen.getByLabelText('Expense date')).toHaveAccessibleDescription(/Choose a date from/);
    expect(screen.getByLabelText('Amount (₹)')).toHaveAccessibleDescription(
      'Enter an amount from ₹0.01 to ₹9,99,99,999.99 with at most 2 decimals',
    );
    expect(s.count(CREATE)).toBe(0);
  });

  it('says what to change in the vendor and in an amount with commas (B-059)', async () => {
    const s = server();
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await type('Paid to', '<b>x</b>');
    await type('Amount (₹)', '12,500.00');
    await save();
    expect(await screen.findByText('Paid to must start with a letter or a digit.')).toBeInTheDocument();
    expect(screen.getByLabelText('Paid to')).toHaveAccessibleDescription(
      /Paid to must start with a letter or a digit\./,
    );
    expect(screen.getByLabelText('Amount (₹)')).toHaveAccessibleDescription(
      'Type the amount without commas, for example 12500.00.',
    );
    expect(s.count(CREATE)).toBe(0);
  });

  it('saves with the uploaded file and opens the expense', async () => {
    const s = server();
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.upload(screen.getByLabelText('Bill files'), pdf);
    expect(await screen.findByRole('button', { name: 'Remove PDF 1' })).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled());
    await save();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/expenses/${EXPENSE_ID}`));
    expect(s.calls.find((c) => c.key === CREATE)?.body).toEqual({
      expenseDate: todayIst(),
      category: 'WATER',
      vendor: 'Tanker',
      amount: '1250.5',
      fileIds: ['file-1'],
    });
  });

  it('cannot be saved while a file is on its way', async () => {
    let answer: (r: Response) => void = () => undefined;
    const s = server({ [UPLOAD]: () => new Promise<Response>((resolve) => (answer = resolve)) });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.upload(screen.getByLabelText('Bill files'), pdf);
    await waitFor(() => expect(s.count(UPLOAD)).toBe(1));
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled();
    fireEvent.submit(screen.getByLabelText('Paid to').closest('form')!);
    answer(json({ id: 'file-1', kind: 'PDF', sizeBytes: 14 }, 201));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled());
    expect(s.count(CREATE)).toBe(0);
  });

  const NOT_UPLOADED = 'This file was not uploaded. Remove it or choose it again.';
  const gif = new File(['GIF89a, not a bill'], 'bill.gif', { type: 'application/pdf' });

  it.each([
    ['the storage does not answer', false, pdf, () => problem(503, 'FILE_STORAGE_UNAVAILABLE')],
    ['the storage does not answer, approval On', true, pdf, () => problem(503, 'FILE_STORAGE_UNAVAILABLE')],
    ['the server refuses it', false, pdf, () => problem(422, 'FILE_REFUSED', { reason: 'UNREADABLE' })],
    ['the virus check refuses it', false, pdf, () => problem(422, 'FILE_REFUSED', { reason: 'VIRUS' })],
    ['the virus check is not available', true, pdf, () => problem(503, 'FILE_SCAN_UNAVAILABLE')],
    ['the upload limit is reached', true, pdf, () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 60 })],
    ['its kind is not accepted', false, gif, () => json({}, 500)],
  ])('saves nothing without the chosen file: %s (F-008 AC-1.13, 1.14)', async (_, approvalRequired, file, answer) => {
    let broken = true;
    const s = server({
      'GET /api/v1/expense-settings': () => json({ approvalRequired, version: 1, approvers: 2 }),
      [UPLOAD]: () => (broken ? answer() : json({ id: 'file-1', kind: 'PDF', sizeBytes: 14 }, 201)),
    });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    if (approvalRequired) await screen.findByTestId('will-wait');
    const chooser = screen.getByLabelText<HTMLInputElement>('Bill files');
    fireEvent.change(chooser, { target: { files: [file] } });
    const remove = await screen.findByRole('button', { name: `Remove ${file.name}` });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled());
    expect(screen.queryByText(NOT_UPLOADED)).not.toBeInTheDocument();
    await save();
    expect(await screen.findByText(NOT_UPLOADED)).toHaveAttribute('role', 'alert');
    expect(remove.closest('li')).toHaveTextContent(NOT_UPLOADED);
    expect(screen.getByLabelText('Paid to')).toHaveValue(' Tanker ');
    expect(screen.getByLabelText('Amount (₹)')).toHaveValue('1250.5');
    await save();
    expect(s.count(CREATE)).toBe(0);
    expect(router.push).not.toHaveBeenCalled();

    // chosen again (the same name takes its place, B-068), and this time it works
    broken = false;
    fireEvent.change(chooser, { target: { files: [new File([pdf], file.name, { type: pdf.type })] } });
    await screen.findByRole('button', { name: 'Remove PDF 1' });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled());
    expect(screen.queryByText(NOT_UPLOADED)).not.toBeInTheDocument();
    await save();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    expect(s.calls.find((c) => c.key === CREATE)?.body).toMatchObject({ fileIds: ['file-1'] });
  });

  it('is saved without the failed file only after it was removed from the list (F-008 AC-1.14)', async () => {
    let n = 0;
    const s = server({
      [UPLOAD]: () =>
        ++n === 1 ? json({ id: 'good', kind: 'PDF', sizeBytes: 14 }, 201) : problem(503, 'FILE_STORAGE_UNAVAILABLE'),
    });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.upload(screen.getByLabelText('Bill files'), [
      pdf,
      new File(['%PDF-1.7\n%%EOF'], 'second.pdf', { type: 'application/pdf' }),
    ]);
    const remove = await screen.findByRole('button', { name: 'Remove second.pdf' });
    await save();
    expect(await screen.findAllByText(NOT_UPLOADED)).toHaveLength(1);
    expect(s.count(CREATE)).toBe(0);
    await userEvent.click(remove);
    await save();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    expect(s.calls.find((c) => c.key === CREATE)?.body).toMatchObject({ fileIds: ['good'] });
  });

  it('shows wrong fields and the failed file at once', async () => {
    const s = server({ [UPLOAD]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE') });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await userEvent.upload(screen.getByLabelText('Bill files'), pdf);
    await screen.findByRole('button', { name: `Remove ${pdf.name}` });
    await save();
    expect(await screen.findByText(NOT_UPLOADED)).toBeInTheDocument();
    expect(screen.getAllByText('This field is required')).toHaveLength(3);
    expect(s.count(CREATE)).toBe(0);
  });

  it('keeps values, files and the key after a failure; the second try is the same request (AC-1.7, 1.8)', async () => {
    let tries = 0;
    const s = server({
      [CREATE]: () => (++tries === 1 ? problem(503, 'FILE_STORAGE_UNAVAILABLE') : json(expenseDetails(), 201)),
    });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.upload(screen.getByLabelText('Bill files'), pdf);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled());
    await save();
    expect(await screen.findByText('Files cannot be saved right now. Please try again.')).toBeInTheDocument();
    expect(screen.getByLabelText('Paid to')).toHaveValue(' Tanker ');
    expect(screen.getByRole('button', { name: 'Remove PDF 1' })).toBeInTheDocument();
    expect(router.push).not.toHaveBeenCalled();
    await save();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    const sent = s.calls.filter((c) => c.key === CREATE);
    expect(sent[1]!.body).toEqual(sent[0]!.body);
    expect(keys(s)).toHaveLength(2);
    expect(new Set(keys(s)).size).toBe(1);
  });

  it('two quick presses send one request', async () => {
    const s = server({ [CREATE]: () => new Promise<Response>(() => undefined) });
    renderApp(<ExpenseFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.dblClick(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByRole('button', { name: 'Saving…' })).toBeDisabled();
    expect(s.count(CREATE)).toBe(1);
  });

  it('a form that was saved already with other content links to that expense', async () => {
    renderApp(<ExpenseFormScreen />, {
      fetch: server({ [CREATE]: () => problem(409, 'EXPENSE_ALREADY_SAVED', { expenseId: EXPENSE_ID }) }).fetch,
    });
    await fill();
    await save();
    expect(await screen.findByRole('link', { name: 'Open the saved expense' })).toHaveAttribute(
      'href',
      `/expenses/${EXPENSE_ID}`,
    );
  });

  it('shows a field error of the server at its field', async () => {
    renderApp(<ExpenseFormScreen />, {
      fetch: server({
        [CREATE]: () =>
          problem(400, 'VALIDATION_FAILED', {
            fieldErrors: [{ field: 'vendor', messageKey: 'validation.text', message: 'x' }],
          }),
      }).fetch,
    });
    await fill();
    await save();
    await waitFor(() =>
      expect(screen.getByLabelText('Paid to')).toHaveAccessibleDescription(/contains characters that are not allowed/),
    );
  });
});

describe('change an expense (US-4)', () => {
  const files = [{ id: 'old', kind: 'PDF', position: 1, sizeBytes: 9 }] as never;
  const change = (routes: Routes = {}, over: object = {}) =>
    server({ [`GET ${ONE}`]: () => json(expenseDetails({ files, ...over })), ...routes });

  it('starts with the present values and files and sends the version that was seen', async () => {
    const s = change({ [`PUT ${ONE}`]: () => json(expenseDetails()) });
    renderApp(<ExpenseFormScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    expect(await screen.findByLabelText('Paid to')).toHaveValue('Sharma Electricals');
    await type('Amount (₹)', '99');
    await userEvent.click(screen.getByRole('button', { name: 'Remove PDF 1' }));
    await save();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/expenses/${EXPENSE_ID}`));
    expect(s.calls.find((c) => c.key === `PUT ${ONE}`)?.body).toMatchObject({ version: 4, amount: '99', fileIds: [] });
    expect(s.calls.some((c) => c.key.startsWith('DELETE'))).toBe(false);
  });

  it('a change is not saved either without the file that failed (F-008 AC-1.13)', async () => {
    const s = change({
      [`PUT ${ONE}`]: () => json(expenseDetails()),
      [UPLOAD]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE'),
    });
    renderApp(<ExpenseFormScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await screen.findByLabelText('Paid to');
    await userEvent.upload(screen.getByLabelText('Bill files'), pdf);
    await screen.findByRole('button', { name: `Remove ${pdf.name}` });
    await save();
    expect(await screen.findByText(/^This file was not uploaded/)).toBeInTheDocument();
    expect(s.count(`PUT ${ONE}`)).toBe(0);
  });

  it('somebody else was faster: the message of AC-4.7, the values stay, and a link opens it again', async () => {
    const s = change({ [`PUT ${ONE}`]: () => problem(409, 'CONCURRENT_MODIFICATION') });
    renderApp(<ExpenseFormScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await screen.findByLabelText('Paid to');
    await type('Paid to', 'Mine');
    await save();
    expect(
      await screen.findByText('This expense was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open the expense again' })).toHaveAttribute(
      'href',
      `/expenses/${EXPENSE_ID}`,
    );
    expect(screen.getByLabelText('Paid to')).toHaveValue('Mine');
  });

  it('shows no form when it may not be changed (AC-4.3, 4.4)', async () => {
    const s = change({}, { status: 'REJECTED', senderName: 'Meera Joshi', allowed: { change: false, cancel: true } });
    renderApp(<ExpenseFormScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    expect(await screen.findByText('Only Meera Joshi can change this expense now')).toBeInTheDocument();
    expect(screen.queryByLabelText('Paid to')).not.toBeInTheDocument();
  });
});
