import { BillsListScreen } from '@/components/billing/BillsListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-24: the bills of the society (BILLS_VIEW). `?month=2026-12`, `?flatId=` and `?chargeId=` set the first filters. */
export default async function Page({
  searchParams,
}: {
  searchParams: Promise<{ month?: string; flatId?: string; chargeId?: string }>;
}) {
  const { month, flatId, chargeId } = await searchParams;
  const valid = (v: string | undefined, pattern: RegExp) => (v && pattern.test(v) ? v : '');
  return (
    <RequirePermission permission="BILLS_VIEW">
      <BillsListScreen
        initialMonth={valid(month, /^\d{4}-(0[1-9]|1[0-2])$/)}
        initialFlatId={valid(flatId, /^[0-9a-f-]{36}$/i)}
        initialChargeId={valid(chargeId, /^[0-9a-f-]{36}$/i)}
      />
    </RequirePermission>
  );
}
