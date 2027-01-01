import { describe, expect, it } from 'vitest';
import { COMPLAINT_CATEGORIES, COMPLAINT_FIGURE_FILTERS, DASHBOARD_LINKS, DUES_BANDS } from '../constants';
import { EXPENSE_CATEGORIES } from '../validation/expenses';
import { linkFilters } from './linkFilters';
import { isDay, pickFilters } from './pickFilters';

describe('pickFilters (F-012 T-12)', () => {
  const spec = { status: ['OPEN'], day: isDay };
  it('takes only the named filters with an allowed value', () => {
    expect(pickFilters({ status: 'OPEN', day: '2026-12-31', role: 'x' }, spec)).toEqual({
      status: 'OPEN',
      day: '2026-12-31',
    });
    expect(pickFilters({ status: "OPEN' or 1=1", day: '2026-02-30' }, spec)).toEqual({});
    expect(pickFilters({ status: ['OPEN', 'OPEN'], day: undefined }, spec)).toEqual({});
    expect(pickFilters({ status: '' }, spec)).toEqual({});
  });
  it('"all" switches a filter off', () => expect(pickFilters({ status: 'all' }, spec)).toEqual({ status: '' }));
  it.each(['2026-13-01', '2026-00-10', '1999-12-31', '2100-01-01', '2026-1-1', '2026-12-31T00:00', '1e2'])(
    '%s is no day',
    (v) => expect(isDay(v)).toBe(false),
  );
});

/** What the page of the list makes of an address, without the filters that are off. */
function read(address: string) {
  const url = new URL(address, 'http://hsp.test');
  const list = url.pathname.slice(1) as keyof typeof linkFilters;
  const filters: Record<string, string> = linkFilters[list](Object.fromEntries(url.searchParams));
  return { list, filters: Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== '')) };
}
const december = { from: '2026-12-01', to: '2026-12-31' };
const L = DASHBOARD_LINKS;

/** The filters are those of `OneSourceIT` (backend), which compares each figure with its list. */
describe('every link of a figure sets exactly the filters of its list (AC-3.9)', () => {
  const billDates = { status: 'ISSUED', billDateFrom: '2026-12-01', billDateTo: '2026-12-31' };
  it.each([
    ['Billed', L.billed.to(december), 'bills', billDates],
    ['Monthly bills', L.billedMonthly.to(december), 'bills', { ...billDates, kind: 'MONTHLY' }],
    ['One-time charges', L.billedOneTime.to(december), 'bills', { ...billDates, kind: 'ONE_TIME' }],
    ['Still outstanding', L.outstanding.to(december), 'bills', billDates],
    [
      'Received',
      L.received.to(december),
      'payments',
      { status: 'RECORDED', receivedFrom: '2026-12-01', receivedTo: '2026-12-31' },
    ],
    ['Total dues', L.totalDues.to(), 'dues', {}],
    ['Overdue', L.overdue.to(), 'dues', { overdueOnly: 'true' }],
    ['Advances', L.advances.to(), 'dues', { view: 'ADVANCE' }],
    ['Spent', L.spent.to('2026-12'), 'expenses', { month: '2026-12', status: 'COUNTED' }],
    ['Waiting', L.waiting.to('2026-12'), 'expenses', { month: '2026-12', status: 'WAITING_APPROVAL' }],
  ])('%s', (_name, address, list, filters) => expect(read(address)).toEqual({ list, filters }));

  it('Billed switches the billing month off and never sets one', () =>
    expect(linkFilters.bills(Object.fromEntries(new URL(L.billed.to(december), 'http://x').searchParams)).month).toBe(
      '',
    ));
  it.each(DUES_BANDS)('the days %s', (band) =>
    expect(read(L.overdueBand.to(band))).toEqual({ list: 'dues', filters: { overdueOnly: 'true', band } }),
  );
  it.each(EXPENSE_CATEGORIES)('spent on %s', (category) =>
    expect(read(L.spentCategory.to('2026-12', category)).filters).toEqual({
      month: '2026-12',
      category,
      status: 'COUNTED',
    }),
  );
  it.each(Object.entries(COMPLAINT_FIGURE_FILTERS))('complaints now: %s', (figure, filter) =>
    expect(read(L.complaintsNow.to(figure))).toEqual({ list: 'complaints', filters: filter }),
  );
  it.each(COMPLAINT_CATEGORIES)('raised: %s', (category) =>
    expect(read(L.raisedInCategory.to(category, december)).filters).toEqual({ category, ...december }),
  );
  it('the phone has the links to the dues and to the complaints of now, no other (AC-12.2)', () =>
    expect(
      Object.entries(L)
        .filter(([, link]) => link.mobile)
        .map(([name]) => name),
    ).toEqual(['totalDues', 'overdue', 'overdueBand', 'complaintsNow']));
});

describe('addresses that were there before', () => {
  it('the weekly summary opens the complaints past target', () =>
    expect(linkFilters.complaints({ pastTarget: 'true' })).toEqual({ pastTarget: 'true' }));
  it('the bills of a month, of a flat and of a charge', () => {
    const id = '00000000-0000-4000-8000-000000000201';
    expect(linkFilters.bills({ month: '2026-12', flatId: id, chargeId: id })).toEqual({
      month: '2026-12',
      flatId: id,
      chargeId: id,
    });
    expect(linkFilters.bills({ month: '2026-13', flatId: '-'.repeat(36), chargeId: 'x' })).toEqual({});
  });
});

describe('the payment form for a cheque of a bank statement (F-012.1 AC-6.5)', () => {
  const good = { amount: '3500.00', receivedOn: '2026-12-07', mode: 'CHEQUE', chequeNumber: '004512' };
  it('takes the four values of its link and nothing else', () =>
    expect(linkFilters.recordPayment({ ...good, receivedFrom: 'X', note: 'Y' })).toEqual(good));
  it.each(['1e2', '-5.00', '5', '5.001', '05.00', '999999999.00', '', '<b>'])('"%s" is no amount', (amount) =>
    expect(linkFilters.recordPayment({ amount })).toEqual({}),
  );
  it('no other way of paying, day or number', () =>
    expect(linkFilters.recordPayment({ mode: 'GOLD', receivedOn: '2026-02-30', chequeNumber: '12 34' })).toEqual({}));
});
