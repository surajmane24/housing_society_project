import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatFormScreen } from '@/components/structure/FlatFormScreen';

export default function EditFlat() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="FLATS_EDIT">
      <FlatFormScreen id={String(id)} />
    </RequirePermission>
  );
}
