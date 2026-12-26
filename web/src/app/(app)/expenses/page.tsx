import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { ExpensesListScreen } from '@/components/expenses/ExpensesListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/**
 * S-45: the expenses (EXPENSES_VIEW). `?month=2026-12` or `month=all`, `?category=` and `?status=` (also `COUNTED`) set the first filters, e.g. from
 * a row of the summary (AC-7.4) or a figure of the dashboard; anything else in the address is ignored.
 */
export default async function Page({ searchParams }: { searchParams: Promise<LinkParams> }) {
  const initial = linkFilters.expenses(await searchParams);
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      {/* another address is another list, also when the page is open already */}
      <ExpensesListScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
