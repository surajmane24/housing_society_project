import { RequirePermission } from '@/components/layout/RequirePermission';
import { BankStatementsScreen } from '@/components/statements/BankStatementsScreen';

/** S-63: the uploaded bank statements (PAYMENTS_MANAGE). */
export default function BankStatementsPage() {
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <BankStatementsScreen />
    </RequirePermission>
  );
}
