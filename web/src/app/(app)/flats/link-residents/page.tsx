import { LinkResidentsScreen } from '@/components/households/LinkResidentsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-16: link residents to flats (RESIDENTS_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="RESIDENTS_MANAGE">
      <LinkResidentsScreen />
    </RequirePermission>
  );
}
