'use client';

import { useMe, useOpenStatementLines } from '@hsp/shared/api';
import { visibleMenu } from '@hsp/shared/auth';
import { formatUnreadCount } from '@hsp/shared/format';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { NotificationBell } from '@/components/notifications/NotificationBell';
import { cn } from '@/lib/utils';

/** The frame of every page after login: the name of the app and the society, and the menu this person may use (AC-3.2). */
export function AppShell({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const pathname = usePathname();
  const me = useMe(useHspClient()).data;
  const items = visibleMenu(me?.permissions ?? [], { platform: 'web', hasFlat: (me?.flatLabels.length ?? 0) > 0 });
  return (
    <div className="min-h-screen">
      <header className="border-b" data-app-header data-print-hide>
        <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-baseline gap-3">
            <span className="text-lg font-semibold">{t('app.name')}</span>
            {me && (
              <span className="text-muted-foreground text-sm" data-testid="society-name">
                {me.society.name}
              </span>
            )}
          </div>
          <nav aria-label={t('shell.menu')} className="flex flex-wrap gap-1">
            <NotificationBell />
            {items
              .filter((item) => item.path !== '/notifications')
              .map((item) => {
                const current = item.path === '/' ? pathname === '/' : pathname.startsWith(item.path);
                return (
                  <Link
                    key={item.path}
                    href={item.path}
                    aria-current={current ? 'page' : undefined}
                    className={cn(
                      'rounded-md px-3 py-2 text-sm font-medium hover:bg-secondary',
                      current && 'bg-secondary',
                    )}
                  >
                    {t(item.labelKey)}
                    {item.path === '/bank-statements' && <OpenStatementLines />}
                  </Link>
                );
              })}
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-4xl px-4 py-6">{children}</main>
    </div>
  );
}

/** AC-10.4: how many lines of all statements nobody has dealt with yet; nothing when there are none or the number is not known. */
function OpenStatementLines() {
  const { t } = useTranslation();
  const count = useOpenStatementLines(useHspClient(), true).data ?? 0;
  if (count === 0) return null;
  return (
    <>
      <span
        aria-hidden="true"
        className="bg-primary text-primary-foreground ml-1 rounded-full px-1.5 text-xs font-semibold"
        data-testid="open-lines"
      >
        {formatUnreadCount(count)}
      </span>{' '}
      <span className="sr-only">({t('statements.menuOpen', { count })})</span>
    </>
  );
}
