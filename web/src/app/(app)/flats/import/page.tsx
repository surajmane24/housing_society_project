import { ImportFlatsScreen } from '@/components/imports/ImportFlatsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-17: import flats and residents from Excel. Only a Society Admin (FLATS_IMPORT); web only (AC-11.12). */
export default function Page() {
  return (
    <RequirePermission permission="FLATS_IMPORT">
      <ImportFlatsScreen />
    </RequirePermission>
  );
}
