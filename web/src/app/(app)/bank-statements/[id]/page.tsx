import { RequirePermission } from '@/components/layout/RequirePermission';
import { StatementScreen } from '@/components/statements/StatementScreen';

/** S-65: one bank statement with its lines (PAYMENTS_MANAGE). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <StatementScreen key={id} id={id} />
    </RequirePermission>
  );
}
