import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticeFormScreen } from '@/components/notices/NoticeFormScreen';

/** S-53: change a notice (NOTICES_MANAGE); the server decides in which status that is possible. */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="NOTICES_MANAGE">
      <NoticeFormScreen id={id} />
    </RequirePermission>
  );
}
