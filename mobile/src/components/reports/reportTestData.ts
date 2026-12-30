import type { DashboardCollections, DashboardIncomeExpenses } from '@hsp/shared/api';
import { ME } from '@/test/server';
import {
  collections as usual,
  incomeExpenses as usualIncome,
  permissionsOf,
  type RoleName,
} from '../../../../packages/shared/test-data/dashboard';

export { complaints, type RoleName } from '../../../../packages/shared/test-data/dashboard';

export const person = (...roles: RoleName[]) => ({
  ...ME,
  flatLabels: roles.some((r) => ['OWNER', 'TENANT', 'FAMILY_MEMBER'].includes(r)) ? ['A-302'] : [],
  roles: roles as string[],
  permissions: permissionsOf(roles),
});

/** The largest amount AC-12.4 names. The sums are on purpose not the sum of their parts: the screen adds up nothing. */
const LARGE = '9999999.99';
export const collections = (month: string): DashboardCollections => {
  const c = usual(month);
  const bands = c.dues.bands.map((b) => (b.band === 'OVER_90' ? { ...b, amount: LARGE } : b));
  return {
    ...c,
    billed: { ...c.billed!, total: LARGE },
    dues: { ...c.dues, bands, total: { ...c.dues.total, amount: LARGE } },
  };
};
export const incomeExpenses = (month: string): DashboardIncomeExpenses => ({
  ...usualIncome(month),
  spent: { count: 3, amount: LARGE },
  waiting: { count: 1, amount: LARGE },
  byCategory: [
    { category: 'ELECTRICITY', count: 2, amount: '18450.75' },
    { category: 'SECURITY', count: 1, amount: LARGE },
  ],
  receivedMinusSpent: `-${LARGE}`,
});
