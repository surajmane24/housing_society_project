'use client';

import {
  ApiError,
  billingSettingsKey,
  describeError,
  fieldErrorTexts,
  useBillingSettings,
  useSaveBillingSettings,
  type BillingSettings,
  type BillingSettingsInput,
  describeFailedRead,
} from '@hsp/shared/api';
import { addMonths, currentMonthIst, formatMonth, monthRange } from '@hsp/shared/format';
import { billingSettingsSchema, LATE_FEE_METHODS, type BillingSettingsFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm, type UseFormReturn } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextAreaField } from '@/components/form/TextAreaField';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { ReminderSettingsSection } from '@/components/notifications/ReminderSettingsSection';

const FIELDS = ['firstBillingMonth', 'billDay', 'dueDays', 'billNote', 'autoBilling'] as const;
const LATE_SERVER_FIELDS = {
  'lateFee.rate': 'lateRate',
  'lateFee.amount': 'lateAmount',
  'lateFee.graceDays': 'lateGrace',
} as const;

function toForm(s: BillingSettings): BillingSettingsFormInput {
  return {
    autoBilling: s.autoBilling ?? false,
    firstBillingMonth: s.firstBillingMonth ?? '',
    billDay: String(s.billDay ?? 1),
    dueDays: String(s.dueDays ?? 15),
    billNote: s.billNote ?? '',
    lateMethod: s.lateFee?.method ?? 'OFF',
    lateRate: s.lateFee?.rate ?? '12.00',
    lateAmount: s.lateFee?.amount ?? '',
    lateGrace: String(s.lateFee?.graceDays ?? 0),
  };
}

/** S-19: the billing settings (AC-4.1 to 4.6). */
export function BillingSettingsScreen() {
  const { t } = useTranslation();
  const settings = useBillingSettings(useHspClient());
  if (settings.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('billing.settings.title')}</h1>
      <BillingTabs />
      {settings.data ? (
        <SettingsForm settings={settings.data} />
      ) : (
        <FormAlert>{describeFailedRead(settings.error, t, t('billing.settings.loadFailed'))}</FormAlert>
      )}
      <ReminderSettingsSection />
    </section>
  );
}

function lateFeeInput(v: BillingSettingsFormInput): NonNullable<BillingSettingsInput['lateFee']> {
  if (v.lateMethod === 'SIMPLE_INTEREST')
    return { method: 'SIMPLE_INTEREST', rate: (v.lateRate ?? '').trim(), graceDays: Number(v.lateGrace) };
  if (v.lateMethod === 'FIXED_AMOUNT')
    return { method: 'FIXED_AMOUNT', amount: (v.lateAmount ?? '').trim(), graceDays: Number(v.lateGrace) };
  return { method: 'OFF' };
}

/** The late-fee part of S-19 (F-005 US-10): the method, its rate or amount, and the grace days. */
function LateFeeSection({ form }: { form: UseFormReturn<BillingSettingsFormInput> }) {
  const { t } = useTranslation();
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const method = form.watch('lateMethod') ?? 'OFF';
  return (
    <Card>
      <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
        <h2 className="text-lg font-semibold sm:col-span-2">{t('billing.settings.lateFee.title')}</h2>
        <FormField id="lateMethod" label={t('billing.settings.lateFee.method')}>
          {(p) => (
            <NativeSelect {...p} {...form.register('lateMethod')}>
              {LATE_FEE_METHODS.map((m) => (
                <option key={m} value={m}>
                  {t(`billing.settings.lateFee.methods.${m}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
        {method === 'SIMPLE_INTEREST' && (
          <TextField
            id="lateRate"
            label={t('billing.settings.lateFee.rate')}
            hint={t('billing.settings.lateFee.rateHint')}
            inputMode="decimal"
            error={msg(errors.lateRate?.message)}
            {...form.register('lateRate')}
          />
        )}
        {method === 'FIXED_AMOUNT' && (
          <TextField
            id="lateAmount"
            label={t('billing.settings.lateFee.amount')}
            inputMode="decimal"
            error={msg(errors.lateAmount?.message)}
            {...form.register('lateAmount')}
          />
        )}
        {method !== 'OFF' && (
          <TextField
            id="lateGrace"
            label={t('billing.settings.lateFee.grace')}
            hint={t('billing.settings.lateFee.graceHint')}
            inputMode="numeric"
            error={msg(errors.lateGrace?.message)}
            {...form.register('lateGrace')}
          />
        )}
        <p className="text-muted-foreground text-sm sm:col-span-2">
          {method === 'OFF' ? t('billing.settings.lateFee.offHint') : t('billing.settings.lateFee.nextBill')}
        </p>
      </CardContent>
    </Card>
  );
}

function SettingsForm({ settings }: { settings: BillingSettings }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const save = useSaveBillingSettings(client);
  const queryClient = useQueryClient();
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [missing, setMissing] = useState<string[]>([]);
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<BillingSettingsFormInput>({
    resolver: zodResolver(billingSettingsSchema),
    defaultValues: toForm(settings),
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const { reset } = form;
  // the values of the server win after a save or a refresh (the version changes)
  useEffect(() => reset(toForm(settings)), [settings, reset]);

  const current = currentMonthIst();
  const options = monthRange(addMonths(current, -12), addMonths(current, 12));
  if (settings.firstBillingMonth && !options.includes(settings.firstBillingMonth))
    options.push(settings.firstBillingMonth);
  const locked = Boolean(settings.billsExist);

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    setSaved(false);
    setConflict(false);
    setMissing([]);
    const input: BillingSettingsInput = {
      autoBilling: v.autoBilling,
      billDay: Number(v.billDay),
      dueDays: Number(v.dueDays),
      billNote: v.billNote,
      firstBillingMonth: v.firstBillingMonth === '' ? null : v.firstBillingMonth,
      lateFee: lateFeeInput(v),
      ...(settings.version !== undefined && settings.version !== null ? { version: settings.version } : {}),
    };
    try {
      await save.mutateAsync(input);
      setSaved(true);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of FIELDS) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      for (const [server, local] of Object.entries(LATE_SERVER_FIELDS)) {
        if (fields[server]) form.setError(local, { message: fields[server] });
      }
      if (error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION') {
        setConflict(true);
        void queryClient.invalidateQueries({ queryKey: billingSettingsKey });
      } else if (error instanceof ApiError && error.code === 'BILLING_NOT_READY') {
        const list = error.details.missing;
        setMissing(Array.isArray(list) ? list.map(String) : []);
      } else if (Object.keys(fields).length === 0) setFailure(error);
    }
  });

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      {saved && <FormAlert tone="info">{t('billing.settings.saved')}</FormAlert>}
      {conflict && <FormAlert>{t('billing.settings.conflict')}</FormAlert>}
      {missing.length > 0 && (
        <FormAlert>
          {t('billing.settings.notReady')}
          <ul className="list-disc pl-5">
            {missing.map((m) => (
              <li key={m}>{t(`billing.settings.missing.${m}`, { defaultValue: m })}</li>
            ))}
          </ul>
        </FormAlert>
      )}
      <Card>
        <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
          <FormField
            id="firstBillingMonth"
            label={t('billing.settings.firstMonth')}
            hint={locked ? t('billing.settings.firstMonthLocked') : t('billing.settings.firstMonthHint')}
            error={msg(errors.firstBillingMonth?.message)}
          >
            {(p) => (
              <NativeSelect {...p} disabled={locked} {...form.register('firstBillingMonth')}>
                <option value="">{t('billing.settings.chooseMonth')}</option>
                {options.map((m) => (
                  <option key={m} value={m}>
                    {formatMonth(m)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
          <TextField
            id="billDay"
            label={t('billing.settings.billDay')}
            inputMode="numeric"
            error={msg(errors.billDay?.message)}
            {...form.register('billDay')}
          />
          <TextField
            id="dueDays"
            label={t('billing.settings.dueDays')}
            inputMode="numeric"
            error={msg(errors.dueDays?.message)}
            {...form.register('dueDays')}
          />
          <div className="flex items-center gap-2 self-end pb-2">
            <input id="autoBilling" type="checkbox" className="size-4" {...form.register('autoBilling')} />
            <label htmlFor="autoBilling" className="text-sm font-medium">
              {t('billing.settings.autoBilling')}
            </label>
          </div>
          <div className="sm:col-span-2">
            <TextAreaField
              id="billNote"
              label={t('billing.settings.note')}
              hint={t('billing.settings.noteHint')}
              error={msg(errors.billNote?.message)}
              {...form.register('billNote')}
            />
          </div>
        </CardContent>
      </Card>
      <LateFeeSection form={form} />
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <div>
        <Button type="submit" disabled={form.formState.isSubmitting}>
          {form.formState.isSubmitting ? t('billing.settings.saving') : t('billing.settings.save')}
        </Button>
      </div>
    </form>
  );
}
