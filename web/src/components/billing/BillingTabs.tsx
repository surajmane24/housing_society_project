'use client';

import { useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { cn } from '@/lib/utils';

/** The four parts of billing on one row: Bills for everybody who may see bills, the three set-up parts for BILLING_MANAGE (design 6.2). */
export function BillingTabs() {
  const { t } = useTranslation();
  const pathname = usePathname();
  const me = useMe(useHspClient()).data;
  const manage = Boolean(me && hasPermission(me.permissions, 'BILLING_MANAGE'));
  const dues = Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));
  const tabs = [
    { key: 'bills', href: '/bills', show: true },
    { key: 'dues', href: '/dues', show: dues },
    { key: 'payments', href: '/payments', show: dues },
    { key: 'runs', href: '/billing/runs', show: manage },
    { key: 'heads', href: '/billing/heads', show: manage },
    { key: 'opening', href: '/billing/opening-balances', show: dues },
    { key: 'settings', href: '/billing/settings', show: manage },
  ].filter((x) => x.show);
  return (
    <nav aria-label={t('billing.tabs.label')} className="flex flex-wrap gap-1 border-b pb-2" data-print-hide>
      {tabs.map((tab) => {
        const current = pathname === tab.href || pathname.startsWith(`${tab.href}/`);
        return (
          <Link
            key={tab.key}
            href={tab.href}
            aria-current={current ? 'page' : undefined}
            className={cn('hover:bg-secondary rounded-md px-3 py-2 text-sm font-medium', current && 'bg-secondary')}
          >
            {t(`billing.tabs.${tab.key}`)}
          </Link>
        );
      })}
    </nav>
  );
}
