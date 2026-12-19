import { useLocalSearchParams } from 'expo-router';
import { BillScreen } from '@/components/billing/BillScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="MY_BILLS">
      <BillScreen id={String(id)} mode="mine" />
    </RequirePermission>
  );
}
