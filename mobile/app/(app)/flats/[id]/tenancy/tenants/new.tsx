import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { LinkFormScreen } from '@/components/households/LinkForms';

export default function Page() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="RESIDENTS_MANAGE">
      <LinkFormScreen flatId={String(id)} kind="coTenant" />
    </RequirePermission>
  );
}
