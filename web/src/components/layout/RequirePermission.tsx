'use client';

import { hasPermission } from '@hsp/shared/auth';
import { useMe } from '@hsp/shared/api';
import Link from 'next/link';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { buttonVariants } from '@/components/ui/button';

/** A page for people with a permission, or with one of several. Anyone else who opens its address sees "You do not have access" (AC-3.2). */
export function RequirePermission({
  permission,
  children,
}: {
  permission: string | readonly string[];
  children: ReactNode;
}) {
  const { t } = useTranslation();
  const me = useMe(useHspClient());
  if (!me.data) return null;
  const granted = me.data.permissions;
  if ([permission].flat().some((p) => hasPermission(granted, p))) return <>{children}</>;
  return (
    <section className="flex flex-col gap-4" data-testid="forbidden">
      <h1 className="text-2xl font-semibold">{t('forbidden.title')}</h1>
      <p>{t('forbidden.text')}</p>
      <Link href="/" className={buttonVariants({ variant: 'outline', className: 'w-fit' })}>
        {t('menu.home')}
      </Link>
    </section>
  );
}
