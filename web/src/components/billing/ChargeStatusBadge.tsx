'use client';

import type { OneTimeChargeListItem } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

/** The status of a one-time charge, read from its bills: Issued, Partly cancelled or Cancelled. */
export function ChargeStatusBadge({ status }: { status: OneTimeChargeListItem['status'] }) {
  const { t } = useTranslation();
  if (!status) return null;
  return <Badge variant={status === 'ISSUED' ? 'default' : 'secondary'}>{t(`billing.charges.status.${status}`)}</Badge>;
}
