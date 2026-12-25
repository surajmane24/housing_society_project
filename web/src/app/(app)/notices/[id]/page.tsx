import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticeScreen } from '@/components/notices/NoticeScreen';

/** S-51: one notice (NOTICES_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="NOTICES_VIEW">
      <NoticeScreen id={id} />
    </RequirePermission>
  );
}
