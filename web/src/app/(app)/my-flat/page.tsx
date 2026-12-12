import { MyFlatScreen } from '@/components/households/MyFlatScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-18: my flat (MY_FLAT). */
export default function Page() {
  return (
    <RequirePermission permission="MY_FLAT">
      <MyFlatScreen />
    </RequirePermission>
  );
}
