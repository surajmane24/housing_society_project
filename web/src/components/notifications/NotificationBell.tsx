'use client';

import { useMe, useUnreadCount } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatUnreadCount } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';

/** AC-4.2: the bell in the header with the number of unread items ("99+" above 99); asks again every minute and on focus. */
export function NotificationBell() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const allowed = Boolean(me && hasPermission(me.permissions, 'NOTIFICATIONS_OWN'));
  const count = useUnreadCount(client, allowed).data ?? 0;
  if (!allowed) return null;
  const shown = formatUnreadCount(count);
  return (
    <Link
      href="/notifications"
      aria-label={count > 0 ? t('notifications.bell', { count }) : t('notifications.bellNone')}
      className="hover:bg-secondary relative inline-flex items-center rounded-md px-3 py-2 text-sm font-medium"
      data-testid="notification-bell"
    >
      <svg aria-hidden="true" viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth="2">
        <path d="M18 8a6 6 0 1 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0" />
      </svg>
      {shown && (
        <span
          className="bg-primary text-primary-foreground ml-1 rounded-full px-1.5 text-xs font-semibold"
          data-testid="unread-count"
        >
          {shown}
        </span>
      )}
    </Link>
  );
}
