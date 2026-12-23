import { EXPENSE_CATEGORIES, EXPENSE_STATUSES } from '@hsp/shared/validation';
import { ExpensesListScreen } from '@/components/expenses/ExpensesListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

type Params = Record<string, string | string[] | undefined>;

/**
 * S-45: the expenses (EXPENSES_VIEW). `?month=2026-12` or `month=all`, `?category=` and `?status=` (also `COUNTED`) set the first filters, e.g. from
 * a row of the summary (AC-7.4); anything else in the address is ignored.
 */
export default async function Page({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const one = (name: string, allowed: (v: string) => boolean) => {
    const value = params[name];
    return typeof value === 'string' && allowed(value) ? { [name]: value === 'all' ? '' : value } : {};
  };
  const initial = {
    ...one('month', (v) => v === 'all' || /^20\d{2}-(0[1-9]|1[0-2])$/.test(v)),
    ...one('category', (v) => (EXPENSE_CATEGORIES as readonly string[]).includes(v)),
    ...one('status', (v) => v === 'COUNTED' || (EXPENSE_STATUSES as readonly string[]).includes(v)),
  };
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      {/* another address is another list, also when the page is open already */}
      <ExpensesListScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
