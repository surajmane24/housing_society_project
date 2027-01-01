import { RequirePermission } from '@/components/layout/RequirePermission';
import { BankAccountsScreen } from '@/components/statements/BankAccountsScreen';

/** S-66: the bank accounts of the society (PAYMENTS_MANAGE). */
export default function BankAccountsPage() {
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <BankAccountsScreen />
    </RequirePermission>
  );
}
