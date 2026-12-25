import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticesFeedScreen } from '@/components/notices/NoticesFeedScreen';

/** S-50: the notices of the society (NOTICES_VIEW); the server also asks for a current flat or a committee role. */
export default function Page() {
  return (
    <RequirePermission permission="NOTICES_VIEW">
      <NoticesFeedScreen />
    </RequirePermission>
  );
}
