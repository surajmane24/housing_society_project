'use client';

import {
  describeError,
  useMyNotificationSettings,
  useUpdateMyNotificationSettings,
  type MyNotificationSettings,
  describeFailedRead,
} from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { Card, CardContent } from '@/components/ui/card';

/**
 * S-36 (US-9): my own push and e-mail switches per Category. The inbox is shown as always on; a locked switch (Account) is shown
 * on, disabled, with its reason. A change is saved at once. The same component shows the test message (US-12) at its end.
 */
export function NotificationSettingsSection({ children }: { children?: React.ReactNode }) {
  const { t } = useTranslation();
  const settings = useMyNotificationSettings(useHspClient());
  if (settings.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!settings.data)
    return <FormAlert>{describeFailedRead(settings.error, t, t('notificationSettings.loadFailed'))}</FormAlert>;
  return <Settings settings={settings.data}>{children}</Settings>;
}

function Settings({ settings, children }: { settings: MyNotificationSettings; children?: React.ReactNode }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const update = useUpdateMyNotificationSettings(client);
  const change = (category: string, channel: 'PUSH' | 'EMAIL', enabled: boolean) =>
    update.mutate({ preferences: [{ category, channel, enabled }] });
  const pushOff = settings.channels.push === 'NOT_SET_UP';
  const emailOff = settings.channels.email === 'NOT_SET_UP';
  return (
    <Card>
      <CardContent className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('notificationSettings.title')}</h2>
        <p className="text-muted-foreground text-sm">{t('notificationSettings.intro')}</p>
        {update.isError && (
          <FormAlert>{describeError(update.error, t) || t('notificationSettings.saveFailed')}</FormAlert>
        )}
        <ul className="flex flex-col gap-3" data-testid="notification-switches">
          {settings.categories.map((c) => {
            const label = t(`notificationCategory.${c.category}`, { defaultValue: c.category });
            return (
              // BUG-5: every row has the same line (name left, switches right); a locked row adds its reason on a line below
              <li
                key={c.category}
                className="flex flex-col gap-1 border-b pb-3 last:border-b-0"
                data-testid="notification-row"
              >
                <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                  <span className="font-medium">{label}</span>
                  <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
                    <span className="text-muted-foreground">
                      {t('notificationSettings.inApp')}: {t('notificationSettings.alwaysOn')}
                    </span>
                    <Switch
                      id={`${c.category}-PUSH`}
                      label={t('notificationSettings.push')}
                      aria={t('notificationSettings.switchLabel', {
                        category: label,
                        channel: t('notificationSettings.push'),
                      })}
                      checked={c.push.enabled}
                      locked={c.push.locked}
                      busy={update.isPending}
                      onChange={(v) => change(c.category, 'PUSH', v)}
                    />
                    <Switch
                      id={`${c.category}-EMAIL`}
                      label={t('notificationSettings.email')}
                      aria={t('notificationSettings.switchLabel', {
                        category: label,
                        channel: t('notificationSettings.email'),
                      })}
                      checked={c.email.enabled}
                      locked={c.email.locked}
                      busy={update.isPending}
                      onChange={(v) => change(c.category, 'EMAIL', v)}
                    />
                  </div>
                </div>
                {(c.push.locked || c.email.locked) && (
                  <span className="text-muted-foreground text-xs" data-testid="locked-reason">
                    {t('notificationSettings.lockedReason')}
                  </span>
                )}
              </li>
            );
          })}
        </ul>
        <div className="text-muted-foreground flex flex-col gap-1 text-sm">
          {pushOff && <p>{t('notificationSettings.pushNotSetUp')}</p>}
          {emailOff && <p>{t('notificationSettings.emailNotSetUp')}</p>}
          {!settings.email.confirmed && <p>{t('notificationSettings.emailNotConfirmed')}</p>}
          <p>
            {settings.devices === 0
              ? t('notificationSettings.devicesNone')
              : t('notificationSettings.devices', { count: settings.devices })}
          </p>
        </div>
        {children}
      </CardContent>
    </Card>
  );
}

function Switch(props: {
  id: string;
  label: string;
  aria: string;
  checked: boolean;
  locked: boolean;
  busy: boolean;
  onChange: (value: boolean) => void;
}) {
  return (
    <label htmlFor={props.id} className="flex items-center gap-2">
      <input
        id={props.id}
        type="checkbox"
        role="switch"
        className="size-4"
        aria-label={props.aria}
        checked={props.checked}
        disabled={props.locked || props.busy}
        onChange={(e) => props.onChange(e.target.checked)}
      />
      <span aria-hidden="true">{props.label}</span>
    </label>
  );
}
