import type {
  CollectionsReport,
  ComplaintStatistics,
  DashboardCollections,
  DashboardComplaints,
  DashboardIncomeExpenses,
} from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import { ME } from '@/test/renderApp';

/** What `RolePermissions` of the backend gives each role, as far as the dashboard and the reports ask. */
const PERMISSIONS = {
  SOCIETY_ADMIN: ['BILLS_VIEW', 'DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE'],
  TREASURER: ['BILLS_VIEW', 'DUES_VIEW', 'EXPENSES_VIEW'],
  COMMITTEE_MEMBER: ['PEOPLE_VIEW', 'COMPLAINTS_MANAGE'],
  OWNER: ['MY_FLAT', 'MY_BILLS', 'MY_DUES', 'COMPLAINTS_OWN'],
  TENANT: ['MY_FLAT', 'MY_BILLS', 'MY_DUES', 'COMPLAINTS_OWN'],
  FAMILY_MEMBER: ['MY_FLAT', 'COMPLAINTS_OWN'],
} as const;
export type RoleName = keyof typeof PERMISSIONS;
export const person = (...roles: RoleName[]) => ({
  ...ME,
  roles,
  permissions: ['PROFILE_OWN', ...new Set(roles.flatMap((r) => [...PERMISSIONS[r]]))],
});

// the numbers of the wireframe in the requirements, section 6
const AT = '2026-12-26T06:10:00Z'; // 11:40 AM in India
export const dues: DashboardCollections['dues'] = {
  total: { flats: 61, amount: '485120.00' },
  overdue: { flats: 37, amount: '274620.00' },
  bands: [
    { band: 'D1_30', flats: 21, amount: '96400.00' },
    { band: 'D31_60', flats: 9, amount: '71000.00' },
    { band: 'D61_90', flats: 1, amount: '38220.00' },
    { band: 'OVER_90', flats: 3, amount: '69000.00' },
  ],
  advance: { flats: 6, amount: '18400.00' },
};
export const collections = (month = '2026-12'): DashboardCollections => ({
  month,
  asOf: AT,
  billed: { total: '771337.50', monthly: '721337.50', oneTime: '50000.00', outstanding: '210500.00' },
  received: { count: 412, amount: '602300.00' },
  dues,
});
export const incomeExpenses = (month = '2026-12'): DashboardIncomeExpenses => ({
  month,
  spent: { count: 3, amount: '63450.75' },
  waiting: { count: 1, amount: '12500.00' },
  byCategory: [
    { category: 'ELECTRICITY', count: 2, amount: '18450.75' },
    { category: 'SECURITY', count: 1, amount: '45000.00' },
  ],
  received: '2000.00',
  receivedMinusSpent: '-61450.75',
});
export const complaints = (month = '2026-12'): DashboardComplaints => ({
  month,
  asOf: AT,
  now: { open: 7, inProgress: 12, resolved: 4, pastTarget: 3, unassigned: 2, ratingAverage: 4.2, ratingCount: 38 },
  raised: 31,
  closed: { total: 26, confirmed: 15, auto: 9, withdrawn: 2 },
});

export const yearReport = (financialYear = '2026-27'): CollectionsReport => ({
  financialYear,
  madeAt: AT,
  months: [
    {
      month: '2026-04',
      billed: '720000.00',
      received: '690500.00',
      spent: '152000.00',
      receivedMinusSpent: '538500.00',
    },
    { month: '2026-05', billed: '0.10', received: '0.00', spent: '12000.00', receivedMinusSpent: '-12000.00' },
  ],
  // on purpose not the sum of the rows above: the screen shows what the server says and adds up nothing
  total: { billed: '6510337.50', received: '6148900.00', spent: '1390210.25', receivedMinusSpent: '4758689.75' },
  spentByCategory: [{ category: 'SECURITY', count: 9, amount: '405000.00' }],
  spentTotal: '1390210.25',
  dues,
});

export const statistics = (over: Partial<ComplaintStatistics> = {}): ComplaintStatistics => ({
  period: { kind: 'MONTH', value: '2026-12', from: '2026-12-01', to: '2026-12-31' },
  madeAt: AT,
  now: complaints().now,
  categories: COMPLAINT_CATEGORIES.map((category) => ({
    category,
    raised: category === 'LIFT' ? 4 : 0,
    notClosed: category === 'LIFT' ? 1 : 0,
  })),
  total: { raised: 31, notClosed: 6 },
  closed: { total: 26, confirmed: 15, auto: 9, withdrawn: 2 },
  ratings: { average: 4.2, count: 19 },
  ...over,
});
