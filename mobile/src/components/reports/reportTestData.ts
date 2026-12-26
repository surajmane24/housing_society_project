import type { DashboardCollections, DashboardComplaints, DashboardIncomeExpenses } from '@hsp/shared/api';
import { ME } from '@/test/server';

/** What `RolePermissions` of the backend gives each role, as far as the dashboard and its lists ask. */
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
  flatLabels: roles.some((r) => ['OWNER', 'TENANT', 'FAMILY_MEMBER'].includes(r)) ? ['A-302'] : [],
  roles: roles as string[],
  permissions: ['PROFILE_OWN', ...new Set<string>(roles.flatMap((r) => [...PERMISSIONS[r]]))],
});

const AT = '2026-12-26T06:10:00Z'; // 11:40 AM in India
/** The largest amount AC-12.4 names; the sums are on purpose not the sum of their parts, because the screen adds up nothing. */
export const LARGE = '9999999.99';
export const collections = (month: string): DashboardCollections => ({
  month,
  asOf: AT,
  billed: { total: LARGE, monthly: '721337.50', oneTime: '50000.00', outstanding: '210500.00' },
  received: { count: 412, amount: '602300.00' },
  dues: {
    total: { flats: 61, amount: LARGE },
    overdue: { flats: 37, amount: '274620.00' },
    bands: [
      { band: 'D1_30', flats: 21, amount: '96400.00' },
      { band: 'D31_60', flats: 9, amount: '71000.00' },
      { band: 'D61_90', flats: 1, amount: '38220.00' },
      { band: 'OVER_90', flats: 3, amount: LARGE },
    ],
    advance: { flats: 6, amount: '18400.00' },
  },
});
export const incomeExpenses = (month: string): DashboardIncomeExpenses => ({
  month,
  spent: { count: 3, amount: LARGE },
  waiting: { count: 1, amount: LARGE },
  byCategory: [
    { category: 'ELECTRICITY', count: 2, amount: '18450.75' },
    { category: 'SECURITY', count: 1, amount: LARGE },
  ],
  received: '2000.00',
  receivedMinusSpent: `-${LARGE}`,
});
export const complaints = (month: string): DashboardComplaints => ({
  month,
  asOf: AT,
  now: { open: 7, inProgress: 12, resolved: 4, pastTarget: 3, unassigned: 2, ratingAverage: 4.2, ratingCount: 38 },
  raised: 31,
  closed: { total: 26, confirmed: 15, auto: 9, withdrawn: 2 },
});
