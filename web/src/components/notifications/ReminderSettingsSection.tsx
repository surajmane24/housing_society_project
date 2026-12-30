'use client';

import {
  ApiError,
  describeError,
  fieldErrorTexts,
  societyNotificationSettingsKey,
  useMe,
  useSaveSocietyNotificationSettings,
  useSocietyNotificationSettings,
  type SocietyNotificationSettings,
  describeFailedRead,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { societyNotificationSettingsSchema, type SocietyNotificationSettingsFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

function toForm(s: SocietyNotificationSettings): SocietyNotificationSettingsFormInput {
  return {
    autoDuesReminders: s.autoDuesReminders,
    dueSoonDays: String(s.dueSoonDays),
    overdueRepeatDays: String(s.overdueRepeatDays),
    tenantsIncluded: s.tenantsIncluded,
    residentBillPayment: s.residentBillPayment,
  };
}

/** S-38 (US-11): "Reminders and notifications" in the billing settings, for the people with NOTIFICATION_SETTINGS_MANAGE only (AC-11.3). */
export function ReminderSettingsSection() {
  const client = useHspClient();
  const me = useMe(client);
  if (!me.data || !hasPermission(me.data.permissions, 'NOTIFICATION_SETTINGS_MANAGE')) return null;
  return <ReminderSettings />;
}

function ReminderSettings() {
  const { t } = useTranslation();
  const settings = useSocietyNotificationSettings(useHspClient());
  if (settings.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!settings.data)
    return <FormAlert>{describeFailedRead(settings.error, t, t('reminderSettings.loadFailed'))}</FormAlert>;
  return <ReminderForm settings={settings.data} />;
}

function ReminderForm({ settings }: { settings: SocietyNotificationSettings }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const save = useSaveSocietyNotificationSettings(client);
  const queryClient = useQueryClient();
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<SocietyNotificationSettingsFormInput>({
    resolver: zodResolver(societyNotificationSettingsSchema),
    defaultValues: toForm(settings),
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const { reset } = form;
  // the values of the server win after a save or a refresh (the version changes)
  useEffect(() => reset(toForm(settings)), [settings, reset]);

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    setSaved(false);
    setConflict(false);
    try {
      await save.mutateAsync({
        autoDuesReminders: v.autoDuesReminders,
        dueSoonDays: Number(v.dueSoonDays),
        overdueRepeatDays: Number(v.overdueRepeatDays),
        tenantsIncluded: v.tenantsIncluded,
        residentBillPayment: v.residentBillPayment,
        ...(settings.version !== undefined && settings.version !== null ? { version: settings.version } : {}),
      });
      setSaved(true);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['dueSoonDays', 'overdueRepeatDays'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION') {
        setConflict(true);
        void queryClient.invalidateQueries({ queryKey: societyNotificationSettingsKey });
      } else if (Object.keys(fields).length === 0) setFailure(error);
    }
  });

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4" aria-labelledby="reminder-settings-title">
      <Card>
        <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
          <h2 id="reminder-settings-title" className="text-lg font-semibold sm:col-span-2">
            {t('reminderSettings.title')}
          </h2>
          {saved && (
            <div className="sm:col-span-2">
              <FormAlert tone="info">{t('reminderSettings.saved')}</FormAlert>
            </div>
          )}
          {conflict && (
            <div className="sm:col-span-2">
              <FormAlert>{t('reminderSettings.conflict')}</FormAlert>
            </div>
          )}
          <div className="flex flex-col gap-1 sm:col-span-2">
            <div className="flex items-center gap-2">
              <input
                id="autoDuesReminders"
                type="checkbox"
                className="size-4"
                {...form.register('autoDuesReminders')}
              />
              <label htmlFor="autoDuesReminders" className="text-sm font-medium">
                {t('reminderSettings.autoDuesReminders')}
              </label>
            </div>
            <p className="text-muted-foreground text-sm">{t('reminderSettings.autoDuesRemindersHint')}</p>
          </div>
          <TextField
            id="dueSoonDays"
            label={t('reminderSettings.dueSoonDays')}
            hint={t('reminderSettings.dueSoonDaysHint')}
            inputMode="numeric"
            error={msg(errors.dueSoonDays?.message)}
            {...form.register('dueSoonDays')}
          />
          <TextField
            id="overdueRepeatDays"
            label={t('reminderSettings.overdueRepeatDays')}
            hint={t('reminderSettings.overdueRepeatDaysHint')}
            inputMode="numeric"
            error={msg(errors.overdueRepeatDays?.message)}
            {...form.register('overdueRepeatDays')}
          />
          <div className="flex items-center gap-2 sm:col-span-2">
            <input id="tenantsIncluded" type="checkbox" className="size-4" {...form.register('tenantsIncluded')} />
            <label htmlFor="tenantsIncluded" className="text-sm font-medium">
              {t('reminderSettings.tenantsIncluded')}
            </label>
          </div>
          <div className="flex items-center gap-2 sm:col-span-2">
            <input
              id="residentBillPayment"
              type="checkbox"
              className="size-4"
              {...form.register('residentBillPayment')}
            />
            <label htmlFor="residentBillPayment" className="text-sm font-medium">
              {t('reminderSettings.residentBillPayment')}
            </label>
          </div>
          <div className="sm:col-span-2">
            <h3 className="text-sm font-semibold">{t('reminderSettings.channelsTitle')}</h3>
            <ul className="text-muted-foreground list-disc pl-5 text-sm">
              <li>{t('reminderSettings.email', { state: t(`reminderSettings.state.${settings.channels.email}`) })}</li>
              <li>{t('reminderSettings.push', { state: t(`reminderSettings.state.${settings.channels.push}`) })}</li>
            </ul>
          </div>
          {failure !== null && (
            <div className="sm:col-span-2">
              <FormAlert>{describeError(failure, t)}</FormAlert>
            </div>
          )}
          <div className="sm:col-span-2">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? t('reminderSettings.saving') : t('reminderSettings.save')}
            </Button>
          </div>
        </CardContent>
      </Card>
    </form>
  );
}
