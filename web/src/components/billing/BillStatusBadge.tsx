import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

/** "Issued" or "Cancelled" as a badge; the same words on bills, My bills and the bill itself. */
export function BillStatusBadge({ status }: { status: string | undefined }) {
  const { t } = useTranslation();
  if (!status) return null;
  return <Badge variant={status === 'CANCELLED' ? 'destructive' : 'default'}>{t(`billing.status.${status}`)}</Badge>;
}
