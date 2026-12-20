import { RequirePermission } from '@/components/layout/RequirePermission';
import { MyDuesScreen } from '@/components/payments/MyDuesScreen';

export default function Screen() {
  return (
    <RequirePermission permission="MY_DUES">
      <MyDuesScreen />
    </RequirePermission>
  );
}
