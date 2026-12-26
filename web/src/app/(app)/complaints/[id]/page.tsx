import { ComplaintScreen } from '@/components/complaints/ComplaintScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-57: one complaint, for the person who raised it or for a handler; the server decides who sees which view. */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission={['COMPLAINTS_OWN', 'COMPLAINTS_MANAGE']}>
      <ComplaintScreen id={id} />
    </RequirePermission>
  );
}
