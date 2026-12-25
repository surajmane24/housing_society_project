import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticeFormScreen } from '@/components/notices/NoticeFormScreen';

/** S-53: write a notice (NOTICES_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="NOTICES_MANAGE">
      <NoticeFormScreen />
    </RequirePermission>
  );
}
