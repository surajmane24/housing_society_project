import { RequirePermission } from '@/components/layout/RequirePermission';
import { MyPaymentsScreen } from '@/components/payments/MyPaymentsScreen';

export default function Screen() {
  return (
    <RequirePermission permission="MY_DUES">
      <MyPaymentsScreen />
    </RequirePermission>
  );
}
