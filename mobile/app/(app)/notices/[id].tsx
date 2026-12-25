import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticeScreen } from '@/components/notices/NoticeScreen';

export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="NOTICES_VIEW">
      <NoticeScreen id={String(id)} />
    </RequirePermission>
  );
}
