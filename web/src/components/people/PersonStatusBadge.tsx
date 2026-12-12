'use client';

import type { PersonStatus } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

const VARIANT: Record<PersonStatus, 'default' | 'secondary' | 'destructive' | 'outline'> = {
  ACTIVE: 'default',
  INVITED: 'secondary',
  INVITE_EXPIRED: 'outline',
  DEACTIVATED: 'destructive',
};

export function PersonStatusBadge({ status }: { status: PersonStatus }) {
  const { t } = useTranslation();
  return (
    <Badge variant={VARIANT[status]} data-testid="person-status">
      {t(`member.status.${status}`)}
    </Badge>
  );
}
