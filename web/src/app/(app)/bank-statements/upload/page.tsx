import { RequirePermission } from '@/components/layout/RequirePermission';
import { UploadStatementScreen } from '@/components/statements/UploadStatementScreen';

/** S-64: upload a statement (PAYMENTS_MANAGE). */
export default function UploadStatementPage() {
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <UploadStatementScreen />
    </RequirePermission>
  );
}
