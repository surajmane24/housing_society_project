'use client';

import type { Me } from '@hsp/shared/api';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { buttonVariants } from '@/components/ui/button';

/** F-025 AC-7.2: somebody who is logged in and has no address cannot log in again. It has no way to close it. */
export function NoEmailNotice({ me }: { me: Me }) {
  const { t } = useTranslation();
  if (me.email) return null;
  return (
    <div className="flex flex-col items-start gap-3" data-testid="no-email-notice">
      <FormAlert>{t('home.noEmail')}</FormAlert>
      <Link href="/profile/email" className={buttonVariants()}>
        {t('home.addEmail')}
      </Link>
    </div>
  );
}
