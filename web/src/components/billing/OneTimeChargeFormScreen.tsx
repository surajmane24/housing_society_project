'use client';

import {
  ApiError,
  chargeFieldErrors,
  chargeFieldText,
  describeBillingError,
  newRequestKey,
  useChargeDefaults,
  useIssueCharge,
  usePreviewCharge,
  type ChargeDefaults,
  type ChargePreview,
  type OneTimeChargeDetails,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import {
  CHARGE_CATEGORIES,
  chargeBody,
  checkCharge,
  ONE_TIME_APPLIES_TO,
  ONE_TIME_METHODS,
  type ChargeFormValues,
} from '@hsp/shared/validation';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { ChargePreviewPanel } from '@/components/billing/ChargePreviewPanel';
import { FlatPicker, type PickedFlat } from '@/components/form/FlatPicker';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextAreaField } from '@/components/form/TextAreaField';
import { TextField } from '@/components/form/TextField';
import { DetailsRow } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-43: a new one-time charge. The dates come from the server (today in India, the proposed due date), so the form waits for them (AC-1.1). */
export function OneTimeChargeFormScreen() {
  const { t } = useTranslation();
  const defaults = useChargeDefaults(useHspClient());
  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <h1 className="text-2xl font-semibold">{t('billing.charges.new')}</h1>
      {defaults.data ? (
        <ChargeForm defaults={defaults.data} />
      ) : defaults.isPending ? (
        <p className="text-muted-foreground">{t('common.loading')}</p>
      ) : (
        <div className="flex flex-col items-start gap-3">
          <FormAlert>{describeFailedRead(defaults.error, t, t('billing.charges.form.defaultsFailed'))}</FormAlert>
          <Button variant="outline" onClick={() => void defaults.refetch()}>
            {t('common.tryAgain')}
          </Button>
        </div>
      )}
    </div>
  );
}

type Values = Omit<ChargeFormValues, 'flatIds'>;

const emptyForm = (defaults: ChargeDefaults): Values => ({
  title: '',
  category: '',
  description: '',
  method: 'FIXED_PER_FLAT',
  rate: '',
  appliesTo: 'ALL_FLATS',
  dueDate: defaults.dueDate ?? '',
});

/**
 * Three steps on one page: form, preview, result. The request key is made when the form opens and kept for every try, also after "Billing
 * is busy", a lost connection or "The flats changed", so a charge is never issued twice (AC-2.4, design trap 8); only an issued charge ends it.
 * The token of the preview says what was confirmed: the server refuses to issue anything else (AC-2.6).
 */
function ChargeForm({ defaults }: { defaults: ChargeDefaults }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const previewCharge = usePreviewCharge(client);
  const issueCharge = useIssueCharge(client);
  const [key, setKey] = useState(() => newRequestKey());
  const [form, setForm] = useState<Values>(() => emptyForm(defaults));
  const [flats, setFlats] = useState<PickedFlat[]>([]);
  const [picking, setPicking] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [preview, setPreview] = useState<ChargePreview | null>(null);
  const [issued, setIssued] = useState<OneTimeChargeDetails | null>(null);

  const selected = form.appliesTo === 'SELECTED_FLATS';
  const values: ChargeFormValues = { ...form, flatIds: selected ? flats.map((f) => f.flatId) : [] };
  const dates = { min: defaults.chargeDate ?? '', max: defaults.maxDueDate ?? '' };
  const errorOf = (field: string) =>
    errors[field] ? chargeFieldText(errors[field], t, { method: form.method, ...dates }) : undefined;

  /** A changed field loses its error; the amount also when the method changes, the flats also when "applies to" changes. */
  const changed = (fields: string[]) => {
    const gone = new Set(fields);
    if (gone.has('method')) gone.add('rate');
    if (gone.has('appliesTo')) gone.add('flatIds');
    setErrors((e) => Object.fromEntries(Object.entries(e).filter(([field]) => !gone.has(field))));
    setFailure(null);
  };
  const set = (patch: Partial<Values>) => {
    setForm((f) => ({ ...f, ...patch }));
    changed(Object.keys(patch));
  };
  const chooseFlats = (next: PickedFlat[]) => {
    setFlats(next);
    changed(['flatIds']);
  };

  const refuse = (error: unknown) => {
    const fields = chargeFieldErrors(error);
    setErrors(fields);
    setFailure(error);
    // a preview that was refused must not be confirmed again; after "busy", a lost connection or a broken server it still stands
    const refused = error instanceof ApiError && error.status >= 400 && error.status < 500;
    if (refused && error.code !== 'BILLING_BUSY') setPreview(null);
  };

  const makePreview = async () => {
    const found = checkCharge(values, dates);
    setErrors(found);
    setFailure(null);
    if (Object.keys(found).length > 0) return;
    try {
      setPreview(await previewCharge.mutateAsync(chargeBody(values)));
    } catch (error) {
      refuse(error);
    }
  };

  const issue = async () => {
    setFailure(null);
    try {
      const charge = chargeBody(values);
      setIssued(await issueCharge.mutateAsync({ key, charge, previewToken: preview?.previewToken ?? '' }));
    } catch (error) {
      refuse(error);
    }
  };

  const startAgain = () => {
    setKey(newRequestKey());
    setForm(emptyForm(defaults));
    setFlats([]);
    setPicking(false);
    setErrors({});
    setFailure(null);
    setPreview(null);
    setIssued(null);
  };

  const usedFor = failure instanceof ApiError ? failure.details.chargeId : undefined;
  const alert = failure !== null && !(failure instanceof ApiError && failure.code === 'VALIDATION_FAILED') && (
    <FormAlert>
      <p data-testid="charge-failure">{describeBillingError(failure, t)}</p>
      {typeof usedFor === 'string' && (
        <Link href={`/billing/charges/${usedFor}`} className="underline underline-offset-4">
          {t('billing.charges.result.open')}
        </Link>
      )}
    </FormAlert>
  );

  if (issued) {
    return (
      <div className="flex flex-col gap-4">
        <FormAlert tone="info">
          <p className="font-medium">{t('billing.charges.result.title')}</p>
          <p data-testid="charge-result">
            {t('billing.charges.result.summary', {
              count: issued.flatCount ?? 0,
              total: formatInr(issued.total ?? '0'),
            })}
          </p>
        </FormAlert>
        <div className="flex flex-wrap gap-3">
          <Link href={`/billing/charges/${issued.id}`} className={buttonVariants()}>
            {t('billing.charges.result.open')}
          </Link>
          <Button variant="outline" onClick={startAgain}>
            {t('billing.charges.result.another')}
          </Button>
        </div>
      </div>
    );
  }

  if (preview) {
    return (
      <div className="flex flex-col gap-4">
        {alert}
        <ChargePreviewPanel
          title={values.title.trim()}
          preview={preview}
          busy={issueCharge.isPending}
          onBack={() => {
            setPreview(null);
            setFailure(null);
          }}
          onIssue={() => void issue()}
        />
      </div>
    );
  }

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        void makePreview();
      }}
    >
      {/* nothing can be typed while the preview is made, so the preview always belongs to what the form holds */}
      <fieldset disabled={previewCharge.isPending} className="contents">
        <Card>
          <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
            <TextField
              id="charge-title"
              label={t('billing.charges.fields.title')}
              hint={t('billing.charges.form.titleHint')}
              autoComplete="off"
              value={form.title}
              error={errorOf('title')}
              onChange={(e) => set({ title: e.target.value })}
            />
            <FormField id="charge-category" label={t('billing.charges.fields.category')} error={errorOf('category')}>
              {(p) => (
                <NativeSelect {...p} value={form.category} onChange={(e) => set({ category: e.target.value })}>
                  <option value="">{t('billing.charges.form.chooseCategory')}</option>
                  {CHARGE_CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {t(`billing.chargeCategory.${c}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <div className="sm:col-span-2">
              <TextAreaField
                id="charge-description"
                label={t('billing.charges.fields.description')}
                hint={t('billing.charges.form.visible')}
                value={form.description}
                error={errorOf('description')}
                // one line of text (no line breaks are allowed); the box is large so that 200 characters can be read
                onChange={(e) => set({ description: e.target.value.replace(/[\r\n]+/g, ' ') })}
              />
            </div>
            <FormField id="charge-method" label={t('billing.charges.fields.method')} error={errorOf('method')}>
              {(p) => (
                <NativeSelect
                  {...p}
                  value={form.method}
                  onChange={(e) => set({ method: e.target.value as Values['method'] })}
                >
                  {ONE_TIME_METHODS.map((m) => (
                    <option key={m} value={m}>
                      {t(`billing.charges.method.${m}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <TextField
              id="charge-rate"
              label={t(`billing.charges.fields.${form.method === 'PER_SQFT' ? 'rate' : 'amount'}`)}
              inputMode="decimal"
              autoComplete="off"
              value={form.rate}
              error={errorOf('rate')}
              onChange={(e) => set({ rate: e.target.value })}
            />
            <DetailsRow label={t('billing.charges.fields.chargeDate')} testId="charge-date">
              {defaults.chargeDate ? formatDateOnly(defaults.chargeDate) : ''}
            </DetailsRow>
            <TextField
              id="charge-due"
              label={t('billing.charges.fields.dueDate')}
              type="date"
              min={dates.min}
              max={dates.max}
              value={form.dueDate}
              error={errorOf('dueDate')}
              onChange={(e) => set({ dueDate: e.target.value })}
            />
            <FormField
              id="charge-applies"
              label={t('billing.charges.fields.appliesTo')}
              error={errorOf('appliesTo') ?? errorOf('flatIds')}
            >
              {(p) => (
                <NativeSelect
                  {...p}
                  value={form.appliesTo}
                  onChange={(e) => set({ appliesTo: e.target.value as Values['appliesTo'] })}
                >
                  {ONE_TIME_APPLIES_TO.map((a) => (
                    <option key={a} value={a}>
                      {t(`billing.appliesTo.${a}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            {selected && (
              <div className="flex flex-col items-start gap-3 sm:col-span-2" data-testid="charge-flats">
                {flats.length === 0 ? (
                  <p className="text-muted-foreground text-sm">{t('billing.flats.empty')}</p>
                ) : (
                  // the chosen flats with "remove": a flat that was deleted meanwhile is no longer in the chooser, only here
                  <ul className="flex max-h-48 w-full flex-wrap gap-2 overflow-y-auto">
                    {flats.map((f) => (
                      <li key={f.flatId}>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          aria-label={t('billing.flats.remove', { label: f.label })}
                          onClick={() => chooseFlats(flats.filter((x) => x.flatId !== f.flatId))}
                        >
                          {f.label} <span aria-hidden="true">×</span>
                        </Button>
                      </li>
                    ))}
                  </ul>
                )}
                {picking ? (
                  <div className="w-full">
                    <FlatPicker value={flats} onChange={chooseFlats} onDone={() => setPicking(false)} />
                  </div>
                ) : (
                  <Button type="button" variant="outline" onClick={() => setPicking(true)}>
                    {t('billing.charges.form.chooseFlats')}
                  </Button>
                )}
              </div>
            )}
          </CardContent>
        </Card>
        {Object.keys(errors).length > 0 && <FormAlert>{t('billing.charges.form.fixErrors')}</FormAlert>}
        {alert}
        <div className="flex flex-wrap gap-3">
          <Button type="submit">
            {previewCharge.isPending ? t('billing.charges.form.previewing') : t('billing.charges.form.preview')}
          </Button>
          <Link href="/billing/charges" className={buttonVariants({ variant: 'outline' })}>
            {t('common.cancel')}
          </Link>
        </div>
      </fieldset>
    </form>
  );
}
