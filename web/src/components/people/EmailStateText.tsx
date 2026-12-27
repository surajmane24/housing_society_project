'use client';

import type { EmailState } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { cn } from '@/lib/utils';

/** "E-mail: yes / not confirmed / missing" (F-025 AC-7.5). Never the address. */
export function EmailStateText({ state }: { state: EmailState }) {
  const { t } = useTranslation();
  return (
    <span className={cn('whitespace-nowrap', state === 'MISSING' && 'text-destructive font-medium')}>
      {t(`loginEmail.state.${state}`)}
    </span>
  );
}
