import { RequirePermission } from '@/components/layout/RequirePermission';
import { NoticeReadsScreen } from '@/components/notices/NoticeReadsScreen';

/** S-54: the read receipts of a notice (NOTICE_READS_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="NOTICE_READS_VIEW">
      <NoticeReadsScreen id={id} />
    </RequirePermission>
  );
}
