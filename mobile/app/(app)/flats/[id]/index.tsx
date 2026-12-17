import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatScreen } from '@/components/structure/FlatScreen';

export default function Flat() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="FLATS_VIEW">
      <FlatScreen id={String(id)} />
    </RequirePermission>
  );
}
