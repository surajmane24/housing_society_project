'use client';

import { ApiError, describeError, useSendTestNotification } from '@hsp/shared/api';
import { formatWait } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';

/** S-36 (US-12): "Send me a test message" and what became of it per Channel (AC-12.1 to AC-12.3). */
export function TestMessageSection() {
  const { t } = useTranslation();
  const send = useSendTestNotification(useHspClient());
  const error = send.error;
  const limited = error instanceof ApiError && error.code === 'RATE_LIMITED';
  const wait = limited ? Number(error.details.retryAfterSeconds ?? 60) : 0;
  return (
    <div className="flex flex-col gap-3 border-t pt-4" data-testid="test-message">
      <p className="text-muted-foreground text-sm">{t('testMessage.intro')}</p>
      <Button className="w-fit" variant="outline" disabled={send.isPending} onClick={() => send.mutate()}>
        {send.isPending ? t('testMessage.sending') : t('testMessage.button')}
      </Button>
      {limited && <FormAlert>{t('testMessage.limit', { wait: formatWait(wait, t) })}</FormAlert>}
      {error && !limited && <FormAlert>{describeError(error, t) || t('testMessage.failed')}</FormAlert>}
      {send.data && (
        <div>
          <h3 className="text-sm font-semibold">{t('testMessage.resultTitle')}</h3>
          <ul className="flex flex-col gap-1 text-sm" data-testid="test-message-results">
            {send.data.results.map((r) => (
              <li key={r.channel}>
                <span className="font-medium">{t(`testMessage.channel.${r.channel}`)}</span>:{' '}
                {t(`testMessage.status.${r.status}`)}
                {r.reason ? ` (${t(`deliveryReason.${r.reason}`)})` : ''}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
