import { MyBillsScreen } from '@/components/billing/MyBillsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-26: the bills of my flats (MY_BILLS). */
export default function Page() {
  return (
    <RequirePermission permission="MY_BILLS">
      <MyBillsScreen />
    </RequirePermission>
  );
}
