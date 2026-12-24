import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticesFeedScreen } from '@/components/notices/NoticesFeedScreen';

export default function Screen() {
  return (
    <RequirePermission permission="NOTICES_VIEW">
      <NoticesFeedScreen />
    </RequirePermission>
  );
}
