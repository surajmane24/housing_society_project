'use client';

import { ApiError, describeError, useNotificationLogItem } from '@hsp/shared/api';
import { formatDateTime } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-39 details (AC-13.4): the texts as sent per Channel, the masked address and the attempts. Never a token or a full address. */
export function NotificationLogItemScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const query = useNotificationLogItem(useHspClient(), id);
  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const n = query.data;
  if (!n) {
    return (
      <FormAlert>
        {query.error instanceof ApiError && query.error.status === 404
          ? t('notificationLog.notFound')
          : describeError(query.error, t)}
      </FormAlert>
    );
  }
  const type = t(`notificationType.${n.type}`, { defaultValue: n.type });
  const rows = [
    { key: 'when', label: t('notificationLog.columns.when'), value: formatDateTime(n.createdAt) },
    { key: 'type', label: t('notificationLog.type'), value: type },
    {
      key: 'category',
      label: t('notificationLog.category'),
      value: t(`notificationCategory.${n.category}`, { defaultValue: n.category }),
    },
    { key: 'recipient', label: t('notificationLog.columns.recipient'), value: n.recipientName },
    ...(n.flatLabel ? [{ key: 'flat', label: t('notificationLog.columns.flat'), value: n.flatLabel }] : []),
  ];
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('notificationLog.details')}</h1>
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      {n.deliveries.map((d) => (
        <Card key={d.channel}>
          <CardContent className="flex flex-col gap-3 pt-6" data-testid={`delivery-${d.channel}`}>
            <h2 className="text-lg font-semibold">
              {t(`notificationLog.channel.${d.channel}`)}: {t(`deliveryStatus.${d.status}`)}
              {d.reason ? ` (${t(`deliveryReason.${d.reason}`)})` : ''}
            </h2>
            {d.title && (
              <p>
                <span className="text-muted-foreground text-sm">{t('notificationLog.subject')}</span>
                <br />
                <span className="font-medium [overflow-wrap:anywhere]">{d.title}</span>
              </p>
            )}
            {d.body && (
              <p>
                <span className="text-muted-foreground text-sm">{t('notificationLog.body')}</span>
                <br />
                <span className="whitespace-pre-line [overflow-wrap:anywhere]">{d.body}</span>
              </p>
            )}
            {d.addressMasked && (
              <p>
                <span className="text-muted-foreground text-sm">{t('notificationLog.address')}</span>
                <br />
                <span className="font-medium">{d.addressMasked}</span>
              </p>
            )}
            {d.channel !== 'IN_APP' && (
              <div>
                <h3 className="text-sm font-semibold">{t('notificationLog.attempts')}</h3>
                {d.attempts.length === 0 ? (
                  <p className="text-muted-foreground text-sm">{t('notificationLog.attemptsNone')}</p>
                ) : (
                  <ul className="text-sm">
                    {d.attempts.map((a) => (
                      <li key={a.at}>
                        {formatDateTime(a.at)}
                        {a.result ? `: ${a.result}` : ''}
                        {a.reason ? ` (${t(`deliveryReason.${a.reason}`)})` : ''}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}
          </CardContent>
        </Card>
      ))}
      <Link href="/notification-log" className={buttonVariants({ variant: 'outline', className: 'w-fit' })}>
        {t('notificationLog.back')}
      </Link>
    </section>
  );
}
