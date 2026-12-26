import type { DashboardCollections, DashboardComplaints, DashboardIncomeExpenses } from '../api/reports';

/** The dashboard as the server answers, and who may see what, for the screen tests of web and phone (F-012). */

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
export const permissionsOf = (roles: readonly RoleName[]): string[] => [
  'PROFILE_OWN',
  ...new Set(roles.flatMap((r) => [...PERMISSIONS[r]])),
];

// the numbers of the wireframe in the requirements, section 6
export const AT = '2026-12-26T06:10:00Z'; // 11:40 AM in India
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
