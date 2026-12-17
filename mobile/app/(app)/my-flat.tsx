import { RequirePermission } from '@/components/layout/RequirePermission';
import { MyFlatScreen } from '@/components/households/MyFlatScreen';

export default function MyFlat() {
  return (
    <RequirePermission permission="MY_FLAT">
      <MyFlatScreen />
    </RequirePermission>
  );
}
