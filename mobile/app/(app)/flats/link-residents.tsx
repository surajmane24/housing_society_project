import { RequirePermission } from '@/components/layout/RequirePermission';
import { LinkResidentsScreen } from '@/components/households/LinkResidentsScreen';

export default function LinkResidents() {
  return (
    <RequirePermission permission="RESIDENTS_MANAGE">
      <LinkResidentsScreen />
    </RequirePermission>
  );
}
