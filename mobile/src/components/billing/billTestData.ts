/** Bills as the API answers them, for the phone screen tests of F-004. */
export const bill = (extra: Record<string, unknown> = {}) => ({
  id: 'b1',
  billNumber: '2026-27/000001',
  billingMonth: '2026-12',
  billDate: '2026-12-01',
  dueDate: '2026-12-16',
  flatId: 'f1',
  flatLabel: 'BL-101',
  flatUse: 'RESIDENTIAL',
  area: '850.00',
  areaBasis: 'CARPET',
  billedTo: ['Asha Rao'],
  status: 'ISSUED',
  total: '3837.50',
  note: 'Pay by the due date.\nThank you.',
  version: 2,
  society: { name: 'Green Meadows Society', addressLine1: '12 Lake Road', city: 'Pune', pinCode: '411001' },
  lines: [
    { lineNo: 1, headName: 'Maintenance', method: 'PER_SQFT', quantity: '850.00', rate: '2.75', amount: '2337.50' },
    {
      lineNo: 2,
      headName: 'Sinking fund',
      method: 'FIXED_PER_FLAT',
      quantity: '1.00',
      rate: '500.00',
      amount: '500.00',
    },
    {
      lineNo: 3,
      headName: 'Parking (four-wheeler)',
      method: 'PER_UNIT',
      quantity: '2.00',
      rate: '500.00',
      amount: '1000.00',
    },
  ],
  ...extra,
});
export const billItem = (extra: Record<string, unknown> = {}) => ({
  id: 'b1',
  billNumber: '2026-27/000001',
  billingMonth: '2026-12',
  dueDate: '2026-12-16',
  flatId: 'f1',
  flatLabel: 'BL-101',
  billedTo: ['Asha Rao'],
  status: 'ISSUED',
  total: '3837.50',
  ...extra,
});

/** One-time bills (F-006): a title, never a month. */
export const TITLE = '<b>Lift</b> & pump, लिफ्ट';
const oneTime = {
  id: 'b9',
  kind: 'ONE_TIME',
  billingMonth: undefined,
  billNumber: '2026-27/000512',
  title: TITLE,
  billDate: '2026-12-23',
  dueDate: '2027-01-07',
  total: '10000.00',
};
export const oneTimeItem = (extra: Record<string, unknown> = {}) => billItem({ ...oneTime, ...extra });
export const oneTimeBill = (extra: Record<string, unknown> = {}) =>
  bill({
    ...oneTime,
    category: 'REPAIRS',
    description: 'As decided in the <i>SGM</i>',
    lines: [
      {
        lineNo: 1,
        headName: 'Line of the bill',
        source: 'ONE_TIME_CHARGE',
        method: 'PER_SQFT',
        quantity: '850.00',
        rate: '20.00',
        amount: '17000.00',
      },
    ],
    ...extra,
  });
