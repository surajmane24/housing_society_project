import { bill, billItem } from './billTestData';

/** One-time charges and their bills as the API answers them, for the screen tests of F-006. */
export const CHARGE_ID = '00000000-0000-4000-8000-0000000000c1';
export const TITLE = '<b>Lift</b> & pump, लिफ्ट';
export const chargeItem = (extra: Record<string, unknown> = {}) => ({
  id: CHARGE_ID,
  title: TITLE,
  category: 'REPAIRS',
  chargeDate: '2026-12-23',
  dueDate: '2027-01-07',
  flatCount: 248,
  total: '2480000.00',
  status: 'ISSUED',
  issuedByName: 'Meera Joshi',
  issuedAt: '2026-12-23T07:00:00Z',
  ...extra,
});
export const chargeDetails = (extra: Record<string, unknown> = {}) => ({
  ...chargeItem(),
  description: 'As decided in the SGM of 12-Dec-2026',
  method: 'FIXED_PER_FLAT',
  rate: '10000.00',
  appliesTo: 'ALL_FLATS',
  liveBills: 247,
  cancelledBills: 1,
  liveTotal: '2470000.00',
  outstanding: '2460000.00',
  status: 'PARTLY_CANCELLED',
  ...extra,
});
const facts = {
  kind: 'ONE_TIME',
  billingMonth: undefined,
  billNumber: '2026-27/000512',
  title: TITLE,
  billDate: '2026-12-23',
  dueDate: '2027-01-07',
  total: '10000.00',
};
export const oneTimeItem = (extra: Record<string, unknown> = {}) => billItem({ id: 'b9', ...facts, ...extra });
export const oneTimeBill = (extra: Record<string, unknown> = {}) =>
  bill({
    id: 'b9',
    ...facts,
    category: 'REPAIRS',
    description: 'As decided in the <i>SGM</i>',
    lines: [
      {
        lineNo: 1,
        headName: TITLE,
        source: 'ONE_TIME_CHARGE',
        method: 'FIXED_PER_FLAT',
        quantity: '1.00',
        rate: '10000.00',
        amount: '10000.00',
      },
    ],
    ...extra,
  });
