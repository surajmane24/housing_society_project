import { MyBillsScreen } from '@/components/billing/MyBillsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  return (
    <RequirePermission permission="MY_BILLS">
      <MyBillsScreen />
    </RequirePermission>
  );
}
