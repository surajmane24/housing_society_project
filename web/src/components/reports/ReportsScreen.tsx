'use client';

import { useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';

const REPORTS = [
  { name: 'collections', path: '/reports/collections-expenses', permission: 'DUES_VIEW' },
  { name: 'statistics', path: '/reports/complaint-statistics', permission: 'COMPLAINTS_MANAGE' },
] as const;

/** The reports this person may open (F-012 AC-3.2, 3.3). */
export function ReportsScreen() {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  if (!me) return null;
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('reports.title')}</h1>
      <ul className="grid gap-3 sm:grid-cols-2">
        {REPORTS.filter((r) => hasPermission(me.permissions, r.permission)).map((r) => (
          <li key={r.name} className="flex flex-col gap-1 rounded-md border p-4">
            <Link href={r.path} className="font-medium underline underline-offset-4">
              {t(`reports.${r.name}.title`)}
            </Link>
            <p className="text-muted-foreground text-sm">{t(`reports.${r.name}.text`)}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}
