import { json, ME } from '@/test/renderApp';

/** Made-up data for the tests of the bank statement screens. */
export const treasurer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW', 'PAYMENTS_MANAGE'] };
const uuid = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`;

export const account = (n: number, name: string, extra: Record<string, unknown> = {}) => ({
  id: uuid(n),
  name,
  last4: `000${n}`,
  active: true,
  hasLayout: false,
  statements: 0,
  version: 1,
  ...extra,
});
export const MAIN = account(1, 'Saraswat current');
export const SECOND = account(2, 'Sinking fund', { statements: 3 });

export const statement = (n: number, extra: Record<string, unknown> = {}) => ({
  id: uuid(20 + n),
  bankAccount: { id: MAIN.id, name: MAIN.name, last4: MAIN.last4 },
  periodFrom: '2026-12-01',
  periodTo: '2026-12-31',
  fileName: 'december.xlsx',
  uploadedByName: 'Asha Patil',
  uploadedAt: '2027-01-02T05:30:00Z',
  lines: 12,
  linesSum: '123456.50',
  alreadyKnownAtUpload: 0,
  counts: { matched: 5, check: 2, noMatch: 1, done: 3, setAside: 1, recorded: 0, alreadyRecorded: 3, open: 8 },
  ready: { payments: 5, total: '17500.00', flats: 5, needReference: 0 },
  version: 4,
  ...extra,
});
export const statementPage = (items: unknown[], gaps: unknown[] = []) =>
  json({ items, gaps, page: 0, size: 20, totalItems: items.length });

const LAYOUT = {
  headingRow: 5,
  amountForm: 'TWO_COLUMNS',
  columns: { date: 0, text: 1, moneyIn: 3, moneyOut: 2, reference: null, balance: 4, amount: null, drCr: null },
};
export const HOSTILE = '<script>alert(1)</script> =1+1 https://evil.example';
export const preview = (extra: Record<string, unknown> = {}) => ({
  fileHash: 'hash-1',
  fileType: 'XLSX',
  layout: LAYOUT,
  layoutSource: 'PROPOSED',
  headings: ['Txn Date', 'Narration', 'Withdrawal', 'Deposit', 'Balance'],
  firstRows: [],
  sampleRows: [
    { rowNumber: 6, cells: ['01/12/2026', HOSTILE, '', '3,500.00', '13,500.00'] },
    { rowNumber: 8, cells: ['Total', '', '', '', ''] },
  ],
  sampleLines: [
    { rowNumber: 6, date: '2026-12-01', text: HOSTILE, moneyIn: '3500.00', balance: '13500.00' },
    { rowNumber: 8, text: 'Total', problem: 'TOTAL_ROW' },
  ],
  counts: {
    rowsRead: 20,
    moneyIn: 12,
    moneyInSum: '123456.50',
    moneyOut: 5,
    moneyOutSum: '9000.00',
    skipped: [{ reason: 'NO_DATE', rows: 3, firstRowNumbers: [8, 19, 25] }],
    alreadyKnown: 2,
    newLines: 10,
  },
  periodFrom: '2026-12-01',
  periodTo: '2026-12-31',
  warnings: [],
  ...extra,
});

export const flat = (n: number, label: string) => ({ id: uuid(60 + n), label });
/** A line that HSP matched to A-302 by the label in the bank text, ready to be recorded. */
export const line = (n: number, extra: Record<string, unknown> = {}) => ({
  id: uuid(40 + n),
  version: 7,
  rowNumber: 8 + n,
  date: '2026-12-03',
  amount: '3500.00',
  openAmount: '3500.00',
  reference: '633700000001',
  bankText: HOSTILE,
  payerName: 'SUNITA RAO',
  textsRemoved: false,
  kind: 'TRANSFER',
  mode: 'UPI',
  state: 'MATCHED',
  flat: flat(1, 'A-302'),
  reasons: [{ sign: 'FLAT_LABEL', detail: 'A-302' }],
  suggestions: [],
  parts: [],
  effect: { duesNow: '3500.00', kind: 'SETTLES', amount: '0.00' },
  receivedFrom: 'Leela Menon',
  receivedFromSource: 'OWNER',
  needs: [],
  ticked: true,
  hold: false,
  ...extra,
});
export const checkLine = (n: number, extra: Record<string, unknown> = {}) =>
  line(n, {
    state: 'CHECK',
    flat: undefined,
    reasons: [],
    effect: undefined,
    receivedFrom: undefined,
    receivedFromSource: undefined,
    needs: ['FLAT'],
    ticked: false,
    suggestions: [
      { flat: flat(2, 'B-302'), reasons: [{ sign: 'NAME' }, { sign: 'AMOUNT' }] },
      { flat: flat(1, 'A-302'), reasons: [{ sign: 'AMOUNT' }] },
    ],
    ...extra,
  });
export const run = (extra: Record<string, unknown> = {}) => ({
  id: uuid(90),
  statementId: uuid(21),
  lines: 5,
  payments: 5,
  total: '17500.00',
  recordedLines: 0,
  recordedPayments: 0,
  recordedTotal: '0.00',
  failedLines: 0,
  changedLines: 0,
  otherLines: 0,
  remaining: 5,
  finished: false,
  results: [],
  ...extra,
});
