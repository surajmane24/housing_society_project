import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from './client';
import {
  listStatementLines,
  previewStatement,
  previewStatementRows,
  saveStatement,
  statementFileProblem,
} from './statements';

const layout = { headingRow: 5, amountForm: 'TWO_COLUMNS' as const, columns: { date: 0, text: 1, moneyIn: 2 } };
const file = new File(['a,b'], 'statement.csv', { type: 'text/csv' });
const BANK = '00000000-0000-4000-8000-000000000001';

function client(answer: unknown) {
  const sent: Request[] = [];
  const fetch = vi.fn(async (request: Request) => {
    sent.push(request.clone());
    return new Response(JSON.stringify(answer), { headers: { 'content-type': 'application/json' } });
  });
  return { sent, client: createHspClient({ baseUrl: 'http://api.test', fetch: fetch as never }) };
}

describe('bank statements client', () => {
  it('sends the file with its fields in the form and nothing of it in the address', async () => {
    const s = client({ fileHash: 'h' });
    await previewStatement(s.client, { bankAccountId: BANK, file });
    expect(s.sent[0]!.url).toBe('http://api.test/api/v1/bank-statements/preview');
    const form = await s.sent[0]!.formData();
    expect(form.get('bankAccountId')).toBe(BANK);
    expect(form.has('layout')).toBe(false);
    expect((form.get('file') as File).name).toBe('statement.csv');
  });

  it('saves with the key of the press, the hash of the file that was looked at and the confirmed columns', async () => {
    const s = client({ id: 's' });
    await saveStatement(s.client, 'key-1', {
      bankAccountId: BANK,
      file,
      layout,
      fileHash: 'abc',
      accountDigitsConfirmed: true,
    });
    const request = s.sent[0]!;
    expect(new URL(request.url).search).toBe('');
    expect(request.headers.get('Idempotency-Key')).toBe('key-1');
    const form = await request.formData();
    expect(JSON.parse(String(form.get('layout')))).toEqual(layout);
    expect(form.get('fileHash')).toBe('abc');
    expect(form.get('accountDigitsConfirmed')).toBe('true');
  });

  it('reads the first rows again without the file and without their numbers', async () => {
    const s = client({ lines: [{ rowNumber: 1 }] });
    expect(await previewStatementRows(s.client, layout, [{ rowNumber: 6, cells: ['01/12/2026', 'x', '5'] }])).toEqual([
      { rowNumber: 1 },
    ]);
    expect(await s.sent[0]!.json()).toEqual({ layout, rows: [{ cells: ['01/12/2026', 'x', '5'] }] });
  });

  it('leaves empty filters out', async () => {
    const s = client({ items: [] });
    await listStatementLines(s.client, BANK, { tab: 'CHECK', search: '' });
    expect(new URL(s.sent[0]!.url).search).toBe('?tab=CHECK');
  });

  it('stops only what is certain before it is sent; what the file is decides the server', () => {
    expect(statementFileProblem({ size: 0 })).toBe('empty');
    expect(statementFileProblem({ size: 5 * 1024 * 1024 })).toBeNull();
    expect(statementFileProblem({ size: 5 * 1024 * 1024 + 1 })).toBe('tooLarge');
  });
});
