import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentScreen } from '@/components/payments/PaymentScreen';

export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="MY_DUES">
      <PaymentScreen id={String(id)} scope="own" />
    </RequirePermission>
  );
}
