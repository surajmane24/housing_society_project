import { RequirePermission } from '@/components/layout/RequirePermission';
import { MyDuesScreen } from '@/components/payments/MyDuesScreen';

/** S-33: my dues and payments (MY_DUES). */
export default function Page() {
  return (
    <RequirePermission permission="MY_DUES">
      <MyDuesScreen />
    </RequirePermission>
  );
}
