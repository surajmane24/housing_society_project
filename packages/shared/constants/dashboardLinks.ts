/** A month or a financial year with its days, as the filters of the lists need them. */
export interface LinkPeriod {
  /** `yyyy-MM`; the lists that filter by month need it. */
  month: string;
  /** The first and the last day, both included. */
  from: string;
  to: string;
}
type Days = Pick<LinkPeriod, 'from' | 'to'>;

const address = (path: string, filters: Record<string, string> = {}) => {
  const query = Object.entries(filters).map(([name, value]) => `${name}=${encodeURIComponent(value)}`);
  return query.length === 0 ? path : `${path}?${query.join('&')}`;
};
// the bill date decides, never `month`: that is the billing month and would lose one-time bills and bills made late (F-012 AC-4.3)
const bills = ({ from, to }: Days, more: Record<string, string> = {}) =>
  address('/bills', { month: 'all', status: 'ISSUED', billDateFrom: from, billDateTo: to, ...more });

/**
 * From a figure of the dashboard or of a report to the list that shows the same number (F-012 AC-3.9), one table for web and phone.
 * `OneSourceIT` of the backend compares each figure with its list under exactly these filters; `linkFilters` reads them on the page
 * of the list. `list` names the list in words (`dashboard.open.<list>`); `mobile`: the phone has this link too (AC-12.2).
 */
export const DASHBOARD_LINKS = {
  billed: { list: 'bills', mobile: false, to: (p: Days) => bills(p) },
  billedMonthly: { list: 'bills', mobile: false, to: (p: Days) => bills(p, { kind: 'MONTHLY' }) },
  billedOneTime: { list: 'bills', mobile: false, to: (p: Days) => bills(p, { kind: 'ONE_TIME' }) },
  outstanding: { list: 'bills', mobile: false, to: (p: Days) => bills(p) },
  received: {
    list: 'payments',
    mobile: false,
    to: (p: Days) => address('/payments', { status: 'RECORDED', receivedFrom: p.from, receivedTo: p.to }),
  },
  totalDues: { list: 'dues', mobile: true, to: () => address('/dues') },
  overdue: { list: 'dues', mobile: true, to: () => address('/dues', { overdueOnly: 'true' }) },
  overdueBand: { list: 'dues', mobile: true, to: (band: string) => address('/dues', { overdueOnly: 'true', band }) },
  advances: { list: 'dues', mobile: false, to: () => address('/dues', { view: 'ADVANCE' }) },
  spent: {
    list: 'expenses',
    mobile: false,
    to: (month: string) => address('/expenses', { month, status: 'COUNTED' }),
  },
  spentCategory: {
    list: 'expenses',
    mobile: false,
    to: (month: string, category: string) => address('/expenses', { month, category, status: 'COUNTED' }),
  },
  waiting: {
    list: 'expenses',
    mobile: false,
    to: (month: string) => address('/expenses', { month, status: 'WAITING_APPROVAL' }),
  },
  /** `figure`: a key of `COMPLAINT_FIGURE_FILTERS`. */
  complaintsNow: { list: 'complaints', mobile: true, to: (figure: string) => address('/complaints', { figure }) },
  raisedInCategory: {
    list: 'complaints',
    mobile: false,
    to: (category: string, p: Days) => address('/complaints', { category, from: p.from, to: p.to }),
  },
} as const;
