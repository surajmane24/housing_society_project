'use client';

import type { ExpenseStatusName } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

const VARIANTS = {
  RECORDED: 'default',
  APPROVED: 'default',
  WAITING_APPROVAL: 'outline',
  REJECTED: 'destructive',
  CANCELLED: 'secondary',
} as const satisfies Record<ExpenseStatusName, string>;

/** The status of an expense; the two counted ones look alike. */
export function ExpenseStatusBadge({ status }: { status: ExpenseStatusName }) {
  const { t } = useTranslation();
  return <Badge variant={VARIANTS[status]}>{t(`expenses.status.${status}`)}</Badge>;
}
