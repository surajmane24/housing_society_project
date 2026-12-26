import type { CollectionsReport, ComplaintStatistics } from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import { ME } from '@/test/renderApp';
import { AT, complaints, dues, permissionsOf, type RoleName } from '../../../../packages/shared/test-data/dashboard';

export * from '../../../../packages/shared/test-data/dashboard';

export const person = (...roles: RoleName[]) => ({ ...ME, roles, permissions: permissionsOf(roles) });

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
