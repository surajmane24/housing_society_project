import { describe, expect, it, vi } from 'vitest';
import { createI18n } from '../i18n';
import { createHspClient } from './client';
import type { ApiError } from './errors';
import {
  cancelExpense,
  changeExpense,
  changeRefusal,
  createExpense,
  describeExpenseError,
  discardExpenseFile,
  downloadExpenseFile,
  expenseFieldErrors,
  expenseFieldText,
  getExpenseSummary,
  listExpenses,
  uploadExpenseFile,
  type ExpenseDetails,
  type ExpenseInput,
} from './expenses';

function setup(answer: () => Response = () => Response.json({ id: 'e1' })) {
  const seen: { method: string; url: URL; key: string | null; body: string; form?: FormData }[] = [];
  const fetch = vi.fn(async (r: Request) => {
    const multi = r.headers.get('content-type')?.startsWith('multipart/');
    seen.push({
      method: r.method,
      url: new URL(r.url),
      key: r.headers.get('Idempotency-Key'),
      form: multi ? await r.formData() : undefined,
      body: multi ? '' : await r.text(),
    });
    return answer();
  });
  return {
    client: createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch }),
    seen,
  };
}
const form: ExpenseInput = {
  expenseDate: '2026-12-23',
  category: 'WATER',
  vendor: 'Tanker',
  amount: '1' as never,
  fileIds: [],
};
const problem =
  (code: string, more: object = {}) =>
  () =>
    new Response(JSON.stringify({ code, detail: 'server words', ...more }), {
      status: 409,
      headers: { 'content-type': 'application/problem+json' },
    });

describe('expenses API (F-007)', () => {
  it('the list sends only the filters that are set', async () => {
    const s = setup();
    await listExpenses(s.client, { month: '2026-12', category: '', status: 'REJECTED', search: ' tank ', size: 20 });
    expect(Object.fromEntries(s.seen[0]!.url.searchParams)).toEqual({
      month: '2026-12',
      status: 'REJECTED',
      search: 'tank',
      size: '20',
    });
  });

  it('"counted" asks for Recorded and Approved; a text that is too short is not sent (AC-7.4, AC-3.3)', async () => {
    const s = setup();
    await listExpenses(s.client, { status: 'COUNTED', search: 'a' });
    expect(s.seen[0]!.url.searchParams.getAll('status')).toEqual(['RECORDED', 'APPROVED']);
    expect(s.seen[0]!.url.searchParams.has('search')).toBe(false);
  });

  it('a new expense carries the key of its form, a change and a cancel the version that was seen', async () => {
    const s = setup();
    await createExpense(s.client, 'k1', form);
    await changeExpense(s.client, 'e1', 3, form);
    await cancelExpense(s.client, 'e1', { version: 4, reason: 'typed twice' });
    expect(s.seen.map((c) => [c.method, c.url.pathname, c.key])).toEqual([
      ['POST', '/api/v1/expenses', 'k1'],
      ['PUT', '/api/v1/expenses/e1', null],
      ['POST', '/api/v1/expenses/e1/cancel', null],
    ]);
    expect(JSON.parse(s.seen[1]!.body)).toEqual({ ...form, version: 3 });
    expect(JSON.parse(s.seen[2]!.body)).toEqual({ version: 4, reason: 'typed twice' });
  });

  it('an upload never sends the name of the file on the device (AC-2.5)', async () => {
    const s = setup();
    await uploadExpenseFile(s.client, new File(['x'], 'Aadhaar of Ravi.jpg', { type: 'image/jpeg' }));
    expect(s.seen[0]!.url.pathname).toBe('/api/v1/expense-files');
    expect((s.seen[0]!.form!.get('file') as File).name).toBe('file');
  });

  it('takes an upload back, asks for a summary and downloads under the name of the server', async () => {
    const s = setup(() => new Response(null, { status: 204 }));
    await discardExpenseFile(s.client, 'f1');
    expect([s.seen[0]!.method, s.seen[0]!.url.pathname]).toEqual(['DELETE', '/api/v1/expense-files/f1']);

    const m = setup();
    await getExpenseSummary(m.client, '2026-12');
    expect(m.seen[0]!.url.search).toBe('?month=2026-12');

    const d = setup(
      () => new Response('abc', { headers: { 'content-disposition': 'attachment; filename="expense-1.jpg"' } }),
    );
    const file = await downloadExpenseFile(d.client, 'e1', 'f1');
    expect([file.fileName, file.blob.size]).toEqual(['expense-1.jpg', 3]);
    expect(d.seen[0]!.url.pathname).toBe('/api/v1/expenses/e1/files/f1');
  });
});

describe('texts of refusals', () => {
  const i18n = createI18n('en');
  const caught = async (answer: () => Response) =>
    (await getExpenseSummary(setup(answer).client, '2026-12').catch((e: unknown) => e)) as ApiError;

  it('a change by somebody else has the words of AC-4.7; the Sender is named (AC-4.3)', async () => {
    expect(describeExpenseError(await caught(problem('CONCURRENT_MODIFICATION')), i18n.t)).toBe(
      'This expense was changed by someone else. Please open it again.',
    );
    expect(
      describeExpenseError(await caught(problem('EXPENSE_SENDER_ONLY', { senderName: 'Asha Patil' })), i18n.t),
    ).toBe('Only Asha Patil can change this expense now');
  });

  it.each([
    'EXPENSE_ALREADY_SAVED',
    'EXPENSE_APPROVED_LOCKED',
    'EXPENSE_CANCELLED',
    'EXPENSE_SENDER_ONLY',
    'EXPENSE_TOO_OLD',
    'EXPENSE_NOT_WAITING',
    'EXPENSE_OWN_APPROVAL',
    'APPROVAL_NEEDS_TWO',
    'FILE_REFUSED',
    'FILE_NOT_FOUND',
    'FILE_LIMIT_REACHED',
    'FILE_STORAGE_UNAVAILABLE',
  ])('%s has a text in every language', async (code) => {
    const error = await caught(problem(code, { senderName: 'Asha Patil' }));
    const texts = ['en', 'hi', 'mr'].map((l) => describeExpenseError(error, i18n.getFixedT(l)));
    expect(new Set(texts).size).toBe(3);
    for (const text of texts) expect(text).not.toMatch(/server words|errors\.|\{\{/);
  });

  it('field errors keep their message key, and the text names the limits', async () => {
    const error = await caught(
      problem('VALIDATION_FAILED', {
        fieldErrors: [{ field: 'amount', messageKey: 'validation.amountRange', message: 'm' }],
      }),
    );
    expect(expenseFieldErrors(error)).toEqual({ amount: 'validation.amountRange' });
    expect(expenseFieldErrors(new Error('x'))).toEqual({});
    expect(expenseFieldText('validation.amountRange', i18n.t, '2026-12-23')).toBe(
      'Enter an amount from ₹0.01 to ₹9,99,99,999.99 with at most 2 decimals',
    );
    const date = expenseFieldText('validation.dateRange', i18n.t, '2026-12-23');
    expect(date).toContain('23-Dec-2025');
    expect(date).toContain('23-Dec-2026');
    expect(expenseFieldText('validation.fileCount', i18n.t, '2026-12-23')).toBe('At most 5 files can be attached.');
  });

  // AC-B059.1, .2: hi and mr are drafts (D-14)
  it.each([
    ['en', 'Paid to must start with a letter or a digit.', 'Type the amount without commas, for example 12500.00.'],
    ['hi', '"किसे भुगतान किया" किसी अक्षर या अंक से शुरू होना चाहिए।', 'राशि बिना अल्पविराम के लिखें, जैसे 12500.00।'],
    ['mr', '"कोणाला दिले" अक्षराने किंवा अंकाने सुरू झाले पाहिजे.', 'रक्कम स्वल्पविरामाशिवाय लिहा, उदा. 12500.00.'],
  ])('names the first sign of "Paid to" and the commas of an amount in %s', (language, vendor, amount) => {
    const t = i18n.getFixedT(language) as unknown as typeof i18n.t;
    expect(expenseFieldText('validation.vendorStart', t, '2026-12-23')).toBe(vendor);
    expect(expenseFieldText('validation.amountCommas', t, '2026-12-23')).toBe(amount);
  });
});

describe('changeRefusal: why the Change button is missing', () => {
  const expense = (over: object) =>
    ({ status: 'RECORDED', expenseDate: '2026-12-01', allowed: { change: false }, ...over }) as ExpenseDetails;
  it.each([
    [{ allowed: { change: true } }, null],
    [{ status: 'APPROVED' }, 'EXPENSE_APPROVED_LOCKED'],
    [{ status: 'CANCELLED', expenseDate: '2020-01-01' }, 'EXPENSE_CANCELLED'],
    [{ expenseDate: '2025-12-22' }, 'EXPENSE_TOO_OLD'],
    [{ status: 'WAITING_APPROVAL' }, 'EXPENSE_SENDER_ONLY'],
    [{ status: 'REJECTED' }, 'EXPENSE_SENDER_ONLY'],
  ])('%j -> %s', (over, code) => {
    expect(changeRefusal(expense(over), '2026-12-23')).toBe(code);
  });
});
