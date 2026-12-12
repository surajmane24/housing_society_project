import { LinkFormScreen } from '@/components/households/LinkForms';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-15: tenants move out (RESIDENTS_MANAGE). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="RESIDENTS_MANAGE">
      <LinkFormScreen flatId={id} kind="moveOut" />
    </RequirePermission>
  );
}
