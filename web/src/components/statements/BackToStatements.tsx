'use client';

import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { buttonVariants } from '@/components/ui/button';

/** From a page below the bank statements back to their list. */
export function BackToStatements() {
  const { t } = useTranslation();
  return (
    <Link href="/bank-statements" className={buttonVariants({ variant: 'outline' })}>
      {t('statements.title')}
    </Link>
  );
}
