'use client';

import { ApiError, describeError, useInboxItem, useMarkRead } from '@hsp/shared/api';
import { formatDateTime, notificationTarget } from '@hsp/shared/format';
import Link from 'next/link';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/**
 * S-35: one notification with its full text. Opening it marks it read once (AC-4.3). "Open" leads to the page of its Source only
 * while that is still available; otherwise a short note and no data of the Source (AC-4.6).
 */
export function InboxItemScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const query = useInboxItem(client, id);
  const markRead = useMarkRead(client);
  const marked = useRef(false);
  const item = query.data;
  useEffect(() => {
    if (item && !item.read && !marked.current) {
      marked.current = true;
      markRead.mutate(item.id);
    }
  }, [item, markRead]);

  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!item) {
    return (
      <FormAlert>
        {query.error instanceof ApiError && query.error.status === 404
          ? t('notifications.item.loadFailed')
          : describeError(query.error, t)}
      </FormAlert>
    );
  }
  const target = notificationTarget(item.source);
  return (
    <section className="flex flex-col gap-4">
      <Link href="/notifications" className="text-sm underline-offset-4 hover:underline">
        {t('notifications.item.back')}
      </Link>
      <h1 className="text-2xl font-semibold">{item.title}</h1>
      <p className="text-muted-foreground text-sm">
        {formatDateTime(item.createdAt)}
        {item.flatLabel ? ` · ${item.flatLabel}` : ''}
      </p>
      <Card>
        <CardContent>
          <p className="whitespace-pre-line" data-testid="inbox-item-body">
            {item.body}
          </p>
        </CardContent>
      </Card>
      {target && (
        <Link href={target} className={buttonVariants({ variant: 'default' })}>
          {t('notifications.item.open')}
        </Link>
      )}
      {item.source && !target && (
        <p className="text-muted-foreground text-sm">{t('notifications.item.notAvailable')}</p>
      )}
    </section>
  );
}
