/** Payments, accounts and allocations as the API answers them, for the screen tests of F-005. */
export const allocation = (extra: Record<string, unknown> = {}) => ({
  kind: 'BILL',
  billId: 'b1',
  billNumber: '2026-27/000001',
  billingMonth: '2026-12',
  dueDate: '2026-12-16',
  amount: '2000.00',
  outstandingAfter: '337.50',
  ...extra,
});

export const payment = (extra: Record<string, unknown> = {}) => ({
  id: 'p1',
  receiptNumber: 'R/2026-27/000001',
  receiptDate: '2026-12-20',
  flatId: 'f1',
  flatLabel: 'BL-101',
  amount: '2500.00',
  mode: 'UPI',
  reference: 'ABC123456',
  receivedFrom: 'Asha Rao',
  receivedOn: '2026-12-20',
  status: 'RECORDED',
  recordedByName: 'Meera Joshi',
  recordedAt: '2026-12-20T05:00:00Z',
  version: 0,
  receiptAllocations: [allocation(), allocation({ kind: 'ADVANCE', billId: undefined, amount: '500.00' })],
  currentUse: [allocation(), allocation({ kind: 'ADVANCE', billId: undefined, amount: '500.00' })],
  ...extra,
});

export const account = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  societyName: 'Green Meadows Society',
  primaryOwnerName: 'Asha Rao',
  totalDues: '2337.50',
  advance: '0.00',
  overdueAmount: '2337.50',
  oldestDueDate: '2026-12-01',
  daysOverdue: 19,
  dues: [
    {
      kind: 'BILL',
      billId: 'b1',
      billNumber: '2026-27/000001',
      billingMonth: '2026-12',
      dueDate: '2026-12-01',
      outstanding: '2337.50',
      overdue: true,
    },
  ],
  ...extra,
});
