import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert } from 'react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { EXPENSE_ID, expenseDetails, viewer } from './expenseTestData';
import { ExpenseScreen } from './ExpenseScreen';

const mockShare = jest.fn(async (...a: unknown[]) => a.length > 0);
jest.mock('@/lib/saveOrShareFile', () => ({ saveOrShareFile: (...a: unknown[]) => mockShare(...a) }));

const ONE = `/api/v1/expenses/${EXPENSE_ID}`;
const files = [
  { id: 'f1', kind: 'PNG', position: 1, sizeBytes: 10, width: 400, height: 200 },
  { id: 'f2', kind: 'PDF', position: 2, sizeBytes: 10 },
] as never;
const bytes = (name: string) => () =>
  new Response(new Blob(['hi']), { headers: { 'content-disposition': `attachment; filename="${name}"` } });
const server = (expense: object, extra: Record<string, () => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(viewer), [`GET ${ONE}`]: () => json(expense), ...extra });

beforeEach(() => mockShare.mockClear());

describe('one expense on the phone (S-47; F-007 AC-3.4)', () => {
  it('shows the fields, "No bill attached" and the history, and nothing to change', async () => {
    const at = '2026-12-23T05:30:00Z';
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, {
      fetch: server(
        expenseDetails({
          status: 'CANCELLED',
          cancelledBy: 'Ravi Kulkarni',
          cancelledAt: at,
          cancelReason: 'typed <b>twice</b>',
        }),
      ).fetch,
    });
    expect((await screen.findByTestId('expense-title')).props.children).toBe('Sharma Electricals');
    for (const text of ['₹12,500.00', 'Cancelled', '23-Dec-2026', 'Repairs and maintenance', 'Pump motor, B wing'])
      expect(screen.getByText(text)).toBeTruthy();
    expect(screen.getByText(/^Asha Patil, 23-Dec-2026/)).toBeTruthy();
    expect(screen.getByText(/^Ravi Kulkarni, 23-Dec-2026/)).toBeTruthy();
    expect(screen.getByText('typed <b>twice</b>')).toBeTruthy();
    expect(screen.getByTestId('no-files').props.children).toBe('No bill attached');
    expect(screen.queryByText('Change')).toBeNull();
    expect(screen.queryByText('Cancel expense')).toBeNull();
  });

  it('says when it does not exist', async () => {
    const s = server({}, { [`GET ${ONE}`]: () => problem(404, 'NOT_FOUND') });
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This expense does not exist.')).toBeTruthy();
  });
});

describe('bill files on the phone (AC-2.6, 2.12)', () => {
  it('shows a picture from memory, on the whole screen and 2.5 times larger', async () => {
    const s = server(expenseDetails({ files }), { [`GET ${ONE}/files/f1`]: bytes('expense-1.png') });
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByLabelText('Enlarge Picture 1'));
    const full = () =>
      screen.getByTestId('picture-full').props as { source: { uri: string }; style: { width: number; height: number } };
    expect(full().source.uri).toBe('data:image/png;base64,aGk=');
    const { width, height } = full().style;
    expect(width).toBe(height * 2);
    await fireEvent.press(screen.getByTestId('picture-zoom'));
    expect(full().style.width).toBe(width * 2.5);
    await fireEvent.press(screen.getByTestId('picture-close'));
    expect(screen.queryByTestId('picture-full')).toBeNull();
    expect(s.count(`GET ${ONE}/files/f2`)).toBe(0);
  });

  it('hands a file with its own type to the share sheet and says when the phone cannot share', async () => {
    const s = server(expenseDetails({ files }), {
      [`GET ${ONE}/files/f1`]: bytes('expense-1.png'),
      [`GET ${ONE}/files/f2`]: bytes('expense-2.pdf'),
    });
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('download-file-1'));
    await waitFor(() => expect(mockShare).toHaveBeenCalledTimes(1));
    expect(mockShare.mock.calls[0]).toEqual([expect.objectContaining({ fileName: 'expense-1.png' }), 'PNG']);
    expect(screen.queryByTestId('download-file-1-error')).toBeNull();
    mockShare.mockResolvedValueOnce(false);
    await fireEvent.press(screen.getByTestId('download-file-2'));
    expect((await screen.findByTestId('download-file-2-error')).props.children).toBe(
      'The file could not be shared from this phone.',
    );
  });

  it('with the storage down the data stays and the files say so', async () => {
    const down = () => problem(503, 'FILE_STORAGE_UNAVAILABLE');
    const s = server(expenseDetails({ files }), { [`GET ${ONE}/files/f1`]: down, [`GET ${ONE}/files/f2`]: down });
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This file cannot be shown right now')).toBeTruthy();
    expect(screen.getByText('₹12,500.00')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('download-file-2'));
    expect((await screen.findByTestId('download-file-2-error')).props.children).toBe(
      'This file cannot be shown right now',
    );
    expect(mockShare).not.toHaveBeenCalled();
  });
});

describe('approve and reject on the phone (US-6)', () => {
  const waiting = (over: object = {}) =>
    expenseDetails({
      status: 'WAITING_APPROVAL',
      senderName: 'Meera Joshi',
      allowed: { change: false, cancel: true, decide: true },
      ...over,
    });
  const sent = (s: ReturnType<typeof server>, what: string) =>
    s.calls.filter((c) => c.key === `POST ${ONE}/${what}`).map((c) => c.body);

  it('approves after a question, with the version that was seen (AC-6.1, 6.4)', async () => {
    const question = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    let now = waiting();
    const s = server(
      {},
      {
        [`GET ${ONE}`]: () => json(now),
        [`POST ${ONE}/approve`]: () => {
          now = expenseDetails({ status: 'APPROVED' });
          return json(now);
        },
      },
    );
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('approve'));
    expect(question.mock.calls[0]?.slice(0, 2)).toEqual([
      'Approve this expense?',
      expect.stringMatching(/^Sharma Electricals, ₹12,500\.00\./),
    ]);
    expect(sent(s, 'approve')).toEqual([]);
    await act(async () => question.mock.calls[0]?.[2]?.at(-1)?.onPress?.());
    await waitFor(() => expect(screen.queryByTestId('approve')).toBeNull());
    expect(sent(s, 'approve')).toEqual([{ version: 4 }]);
    expect(screen.getByText('Approved')).toBeTruthy();
    question.mockRestore();
  });

  it('rejects with a trimmed reason of at least 5 characters (AC-6.3)', async () => {
    let now = waiting();
    const s = server(
      {},
      {
        [`GET ${ONE}`]: () => json(now),
        [`POST ${ONE}/reject`]: () => {
          now = expenseDetails({ status: 'REJECTED', rejectReason: 'no bill attached' });
          return json(now);
        },
      },
    );
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('reject'));
    expect(screen.getByText(/^Meera Joshi sees your reason/)).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('reject-reason'), '   x      ');
    await fireEvent.press(screen.getByTestId('reject-confirm'));
    expect(await screen.findByText('This text is too long or too short')).toBeTruthy();
    expect(sent(s, 'reject')).toEqual([]);
    await fireEvent.changeText(screen.getByTestId('reject-reason'), ' no bill attached ');
    await fireEvent.press(screen.getByTestId('reject-confirm'));
    expect(await screen.findByText('no bill attached')).toBeTruthy();
    expect(sent(s, 'reject')).toEqual([{ version: 4, reason: 'no bill attached' }]);
    expect(screen.queryByTestId('reject-reason')).toBeNull();
  });

  it('somebody was faster: the form closes, the words and the new state stay (AC-6.5)', async () => {
    let now = waiting();
    const s = server(
      {},
      {
        [`GET ${ONE}`]: () => json(now),
        [`POST ${ONE}/reject`]: () => {
          now = expenseDetails({ status: 'APPROVED' });
          return problem(409, 'EXPENSE_NOT_WAITING', { expenseStatus: 'APPROVED' });
        },
      },
    );
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('reject'));
    await fireEvent.changeText(screen.getByTestId('reject-reason'), 'no bill attached');
    await fireEvent.press(screen.getByTestId('reject-confirm'));
    expect(await screen.findByText('This expense is already approved')).toBeTruthy();
    expect(await screen.findByText('Approved')).toBeTruthy();
    expect(screen.queryByTestId('reject')).toBeNull();
    expect(screen.queryByTestId('reject-reason')).toBeNull();
  });

  it('the Sender has no buttons and reads who has to act (AC-6.2)', async () => {
    const own = waiting({ waitingFor: 'OTHERS', allowed: { change: true, cancel: true, decide: false } });
    await renderApp(<ExpenseScreen id={EXPENSE_ID} />, { fetch: server(own).fetch });
    expect((await screen.findByTestId('waiting-for')).props.children).toBe('Waiting for another Admin or Treasurer');
    expect(screen.queryByTestId('approve')).toBeNull();
    expect(screen.queryByTestId('reject')).toBeNull();
  });
});
