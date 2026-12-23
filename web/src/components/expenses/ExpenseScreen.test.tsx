import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { saveDownload } from '@/lib/saveDownload';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { admin, EXPENSE_ID, expenseDetails } from './expenseTestData';
import { ExpenseScreen } from './ExpenseScreen';

vi.mock('@/lib/saveDownload', () => ({ saveDownload: vi.fn() }));
const URL_ = `/api/v1/expenses/${EXPENSE_ID}`;
const FILES = [
  { id: 'f1', kind: 'JPEG', position: 1, sizeBytes: 10, width: 4, height: 3 },
  { id: 'f2', kind: 'PDF', position: 2, sizeBytes: 10 },
];
const bytes = (name: string) =>
  new Response('hi', {
    headers: {
      'content-type': 'application/octet-stream',
      'content-disposition': `attachment; filename="${name}"`,
    },
  });
const server = (expense: object, extra: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(admin), [`GET ${URL_}`]: () => json(expense), ...extra });
const text = async (id: string) => (await screen.findByTestId(`expense-${id}`)).textContent;

describe('expense details (S-47; F-007 AC-3.4)', () => {
  it('shows every field as plain text, "–" for an empty one, and "No bill attached"', async () => {
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, {
      fetch: server(
        expenseDetails({ vendor: 'A <script>alert(1)</script>', billNumber: '=1+1', description: undefined }),
      ).fetch,
    });
    expect(await text('title')).toBe('A <script>alert(1)</script>');
    expect(await text('amount')).toBe('₹12,500.00');
    expect(await text('status')).toBe('Recorded');
    expect(await text('date')).toBe('23-Dec-2026');
    expect(await text('category')).toBe('Repairs and maintenance');
    expect(await text('description')).toBe('–');
    expect(await text('billNumber')).toBe('=1+1');
    expect(await text('paymentMode')).toBe('UPI');
    expect(await text('paymentReference')).toBe('UPI-778');
    expect(await text('entered')).toMatch(/^Asha Patil, 23-Dec-2026/);
    expect(screen.getByText('No bill attached')).toBeInTheDocument();
    expect(document.querySelector('script')).toBeNull();
  });

  it('shows the whole history with both reasons and no action when it is cancelled (AC-4.6)', async () => {
    const at = '2026-12-23T05:30:00Z';
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, {
      fetch: server(
        expenseDetails({
          status: 'CANCELLED',
          changedBy: 'Ravi Kulkarni',
          changedAt: at,
          sentBy: 'Asha Patil',
          sentAt: at,
          rejectedBy: 'Meera Joshi',
          rejectedAt: at,
          rejectReason: 'Bill is missing',
          cancelledBy: 'Ravi Kulkarni',
          cancelledAt: at,
          cancelReason: 'typed twice',
          allowed: { change: false, cancel: false, decide: false },
        }),
      ).fetch,
    });
    expect(await text('changed')).toMatch(/^Ravi Kulkarni, 23-Dec-2026/);
    expect(await text('sent')).toMatch(/^Asha Patil, /);
    expect(await text('rejected')).toMatch(/^Meera Joshi, /);
    expect(await text('rejectReason')).toBe('Bill is missing');
    expect(await text('cancelled')).toMatch(/^Ravi Kulkarni, /);
    expect(await text('cancelReason')).toBe('typed twice');
    expect(screen.queryByRole('link', { name: 'Change' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cancel expense' })).not.toBeInTheDocument();
  });

  it.each([
    [{ status: 'APPROVED' }, 'An approved expense cannot be changed. Cancel it and enter it again.'],
    [{ status: 'WAITING_APPROVAL', senderName: 'Meera Joshi' }, 'Only Meera Joshi can change this expense now'],
    [{ expenseDate: '2020-01-01' }, 'This expense is more than 365 days old and cannot be changed.'],
  ])('says why there is no "Change" (AC-4.3, 4.4, 4.9): %j', async (over, words) => {
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, {
      fetch: server(expenseDetails({ ...(over as object), allowed: { change: false, cancel: true, decide: false } }))
        .fetch,
    });
    expect(await screen.findByTestId('change-refusal')).toHaveTextContent(words);
    expect(screen.queryByRole('link', { name: 'Change' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Cancel expense' })).toBeInTheDocument();
  });

  it('an expense of another society or a wrong address "does not exist"', async () => {
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, {
      fetch: server({}, { [`GET ${URL_}`]: () => problem(404, 'NOT_FOUND') }).fetch,
    });
    expect(await screen.findByText('This expense does not exist.')).toBeInTheDocument();
  });
});

describe('bill files (AC-2.6, 2.12)', () => {
  let objectUrl: ReturnType<typeof vi.fn>;
  beforeEach(() => {
    objectUrl = vi.fn();
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: objectUrl }));
  });
  afterEach(() => vi.unstubAllGlobals());

  it('shows a picture from a data: address and offers a PDF only as a download', async () => {
    const s = server(expenseDetails({ files: FILES as never }), {
      [`GET ${URL_}/files/f1`]: () => bytes('expense-2026-12-23-1.jpg'),
      [`GET ${URL_}/files/f2`]: () => bytes('expense-2026-12-23-2.pdf'),
    });
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    expect(await screen.findByRole('img', { name: 'Picture 1' })).toHaveAttribute('src', 'data:image/jpeg;base64,aGk=');
    expect(objectUrl).not.toHaveBeenCalled();
    expect(s.count(`GET ${URL_}/files/f2`)).toBe(0);
    expect(within(screen.getByTestId('file-2')).queryByRole('img')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Download PDF 2' }));
    await waitFor(() =>
      expect(vi.mocked(saveDownload).mock.calls[0]?.[0]).toMatchObject({ fileName: 'expense-2026-12-23-2.pdf' }),
    );
  });

  it('with the storage down the data stays and each file says that it cannot be shown', async () => {
    const down = () => problem(503, 'FILE_STORAGE_UNAVAILABLE');
    const s = server(expenseDetails({ files: FILES as never }), {
      [`GET ${URL_}/files/f1`]: down,
      [`GET ${URL_}/files/f2`]: down,
    });
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    const first = await screen.findByTestId('file-1');
    expect(await within(first).findByText('This file cannot be shown right now')).toBeInTheDocument();
    expect(s.count(`GET ${URL_}/files/f1`)).toBe(1);
    expect(await text('amount')).toBe('₹12,500.00');
    await userEvent.click(screen.getByRole('button', { name: 'Download PDF 2' }));
    expect(
      await within(screen.getByTestId('file-2')).findByText('This file cannot be shown right now'),
    ).toBeInTheDocument();
  });
});

describe('cancel (AC-4.5, 4.7)', () => {
  const open = async (answer: () => Response) => {
    const s = server(expenseDetails(), { [`POST ${URL_}/cancel`]: answer });
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel expense' }));
    return { s, dialog: within(await screen.findByRole('alertdialog')) };
  };

  it('needs a reason of 5 characters, an emoji being one, and sends the version that was seen', async () => {
    const { s, dialog } = await open(() => json(expenseDetails({ status: 'CANCELLED' })));
    const confirm = dialog.getByRole('button', { name: 'Cancel expense' });
    await userEvent.click(confirm);
    expect(await dialog.findByText('This field is required')).toBeInTheDocument();
    await userEvent.type(dialog.getByRole('textbox'), '  \u{1F600}\u{1F600}\u{1F600} ');
    await userEvent.click(confirm);
    expect(await dialog.findByText('This text is too long or too short')).toBeInTheDocument();
    expect(s.count(`POST ${URL_}/cancel`)).toBe(0);
    await userEvent.clear(dialog.getByRole('textbox'));
    await userEvent.type(dialog.getByRole('textbox'), ' typed twice ');
    await userEvent.click(confirm);
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());
    expect(s.calls.find((c) => c.key === `POST ${URL_}/cancel`)?.body).toEqual({ reason: 'typed twice', version: 4 });
  });

  it('a change by somebody else is told and the expense is read again', async () => {
    const { s, dialog } = await open(() => problem(409, 'CONCURRENT_MODIFICATION'));
    await userEvent.type(dialog.getByRole('textbox'), 'typed twice');
    await userEvent.click(dialog.getByRole('button', { name: 'Cancel expense' }));
    expect(
      await dialog.findByText('This expense was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    await waitFor(() => expect(s.count(`GET ${URL_}`)).toBe(2));
  });
});

describe('approve and reject (US-6)', () => {
  const waiting = (over: object = {}) =>
    expenseDetails({
      status: 'WAITING_APPROVAL',
      counted: false,
      senderName: 'Meera Joshi',
      allowed: { change: false, cancel: true, decide: true },
      ...over,
    });
  const button = (name: string) => screen.findByRole('button', { name });
  const inDialog = async (name: string) =>
    userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name }));
  const sent = (s: ReturnType<typeof server>, what: string) =>
    s.calls.filter((c) => c.key === `POST ${URL_}/${what}`).map((c) => c.body);

  it('approves after a question and shows the new state (AC-6.1)', async () => {
    let now = waiting();
    const s = server(
      {},
      {
        [`GET ${URL_}`]: () => json(now),
        [`POST ${URL_}/approve`]: () => {
          now = expenseDetails({
            status: 'APPROVED',
            version: 5,
            allowed: { change: false, cancel: true, decide: false },
          });
          return json(now);
        },
      },
    );
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await userEvent.click(await button('Approve'));
    expect(screen.getByRole('alertdialog')).toHaveTextContent('Sharma Electricals, ₹12,500.00.');
    await inDialog('Go back');
    expect(sent(s, 'approve')).toEqual([]);
    await userEvent.click(await button('Approve'));
    await inDialog('Approve');
    await waitFor(async () => expect(await text('status')).toBe('Approved'));
    expect(sent(s, 'approve')).toEqual([{ version: 4 }]);
    expect(screen.queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument();
  });

  it('rejects with a reason of 5 characters that is trimmed (AC-6.3)', async () => {
    const s = server(waiting(), { [`POST ${URL_}/reject`]: () => json(waiting({ status: 'REJECTED' })) });
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await userEvent.click(await button('Reject'));
    const dialog = within(await screen.findByRole('alertdialog'));
    expect(dialog.getByText(/^Meera Joshi sees your reason/)).toBeInTheDocument();
    await userEvent.type(dialog.getByLabelText('Reason (5 to 200 characters)'), '   x      ');
    await inDialog('Reject');
    expect(await dialog.findByText('This text is too long or too short')).toBeInTheDocument();
    expect(sent(s, 'reject')).toEqual([]);
    await userEvent.clear(dialog.getByRole('textbox'));
    await userEvent.type(dialog.getByRole('textbox'), ' no bill attached ');
    await inDialog('Reject');
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());
    expect(sent(s, 'reject')).toEqual([{ version: 4, reason: 'no bill attached' }]);
  });

  it.each([
    ['Approve', 'approve'],
    ['Reject', 'reject'],
    ['Cancel expense', 'cancel'],
  ])('"%s" sends the version behind the open dialog, not one read later (AC-6.4)', async (label, call) => {
    let version = 4;
    const s = server(
      {},
      {
        [`GET ${URL_}`]: () => json(waiting({ version })),
        [`POST ${URL_}/${call}`]: () => problem(409, 'CONCURRENT_MODIFICATION'),
      },
    );
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await userEvent.click(await button(label));
    const dialog = within(await screen.findByRole('alertdialog'));
    version = 5;
    window.dispatchEvent(new Event('visibilitychange'));
    await waitFor(() => expect(s.count(`GET ${URL_}`)).toBe(2));
    if (call !== 'approve') await userEvent.type(dialog.getByRole('textbox'), 'typed twice');
    await inDialog(label);
    expect(
      await screen.findByText('This expense was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    expect(sent(s, call)).toMatchObject([{ version: 4 }]);
  });

  it.each([
    ['approve', 'Approve', 'APPROVED', 'This expense is already approved'],
    ['reject', 'Reject', 'REJECTED', 'This expense is already rejected'],
  ])('somebody was faster (AC-6.5): %s', async (call, label, status, words) => {
    let now = waiting();
    const s = server(
      {},
      {
        [`GET ${URL_}`]: () => json(now),
        [`POST ${URL_}/${call}`]: () => {
          now = expenseDetails({ status: status as never, allowed: { change: false, cancel: false, decide: false } });
          return problem(409, 'EXPENSE_NOT_WAITING', { expenseStatus: status });
        },
      },
    );
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await userEvent.click(await button(label));
    if (call === 'reject') await userEvent.type(await screen.findByRole('textbox'), 'no bill attached');
    await inDialog(label);
    expect(await screen.findByTestId('decision-failure')).toHaveTextContent(words);
    await waitFor(() => expect(screen.queryByRole('button', { name: label })).not.toBeInTheDocument());
    expect(screen.getByTestId('decision-failure')).toHaveTextContent(words);
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('the Sender has no buttons and reads who has to act (AC-6.2)', async () => {
    const own = waiting({ waitingFor: 'OTHERS', allowed: { change: true, cancel: true, decide: false } });
    renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: server(own).fetch });
    expect(await screen.findByTestId('waiting-for')).toHaveTextContent('Waiting for another Admin or Treasurer');
    expect(screen.queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument();
  });
});
