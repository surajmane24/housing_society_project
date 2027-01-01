'use client';

import {
  ApiError,
  describeBillingError,
  newRequestKey,
  useFlatAccount,
  usePaymentPreview,
  useRecordPayment,
  type PaymentResult,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatInr, todayIst } from '@hsp/shared/format';
import { checkPayment, paymentBody, PAYMENT_MODES, type PaymentFormValues } from '@hsp/shared/validation';
import Link from 'next/link';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { DetailsList } from '@/components/list/DetailsList';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { AllocationList } from '@/components/payments/AllocationList';
import { OpenDuesList } from '@/components/payments/OpenDuesList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { takeHandedOverPayment } from '@/lib/paymentHandOver';

const AMOUNT = /^\d{1,8}(\.\d{1,2})?$/;

function emptyForm(receivedFrom = ''): PaymentFormValues {
  return {
    amount: '',
    mode: 'UPI',
    receivedOn: todayIst(),
    reference: '',
    chequeNumber: '',
    chequeDate: '',
    bankName: '',
    receivedFrom,
    remark: '',
  };
}

/**
 * S-29: record a payment. The key is made when the form opens and kept for every try until a payment is saved (so a double click or
 * a retry saves once, D-3); "Record another" makes a new one. The preview is asked 300 ms after the last change. A failed save keeps
 * every value. A used reference opens a confirm dialog and sends the same key again with the confirmation (AC-3.1 to 3.8, 12.5).
 */
export function RecordPaymentScreen({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const account = useFlatAccount(client, flatId);
  const record = useRecordPayment(client);
  const [key, setKey] = useState(() => newRequestKey());
  const [form, setForm] = useState<PaymentFormValues>(() => emptyForm());
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [saved, setSaved] = useState<PaymentResult | null>(null);
  const [duplicate, setDuplicate] = useState(false);
  const [asked, setAsked] = useState('');

  // opened for a cheque of a bank statement (F-012.1 AC-6.5): the form is filled, nothing is saved, the person checks and completes it
  useEffect(() => {
    const filled = takeHandedOverPayment(flatId);
    if (Object.keys(filled).length > 0) setForm((f) => ({ ...f, ...filled }));
  }, [flatId]);

  useEffect(() => {
    const id = setTimeout(() => setAsked(AMOUNT.test(form.amount.trim()) ? form.amount.trim() : ''), 300);
    return () => clearTimeout(id);
  }, [form.amount]);
  const preview = usePaymentPreview(client, flatId, asked, asked !== '' && saved === null);

  const set = (patch: Partial<PaymentFormValues>) => setForm((f) => ({ ...f, ...patch }));
  const flatLabel = account.data?.flatLabel ?? '';
  const ownerName = account.data?.primaryOwnerName ?? '';
  // "Received from" starts with the primary owner (AC-3.1). The name arrives with the account, maybe after the person has started typing:
  // it is only put in while the field was never touched, so a late answer never overwrites what was typed.
  const fromTouched = useRef(false);
  useEffect(() => {
    if (ownerName !== '' && !fromTouched.current)
      setForm((f) => (f.receivedFrom === '' ? { ...f, receivedFrom: ownerName } : f));
  }, [ownerName]);

  const send = async (confirm: boolean) => {
    setFailure(null);
    try {
      setSaved(await record.mutateAsync({ key, input: paymentBody(flatId, form, confirm) }));
    } catch (error) {
      if (error instanceof ApiError && error.code === 'PAYMENT_REFERENCE_USED') {
        setFailure(error);
        setDuplicate(true);
      } else if (error instanceof ApiError && error.fieldErrors.length > 0) {
        setErrors(Object.fromEntries(error.fieldErrors.map((f) => [f.field, t(f.messageKey)])));
        setFailure(error);
      } else {
        setFailure(error);
      }
    }
  };

  const submit = () => {
    const found = checkPayment(form, todayIst());
    const mapped = Object.fromEntries(Object.entries(found).map(([k, v]) => [k, t(v)]));
    setErrors(mapped);
    if (Object.keys(found).length > 0) return;
    void send(false);
  };

  if (saved) {
    const p = saved.payment;
    return (
      <div className="flex flex-col gap-4">
        <BillingTabs />
        <FormAlert tone="info">
          <p className="font-medium">{t('payments.form.saved')}</p>
          <p data-testid="saved-receipt">{t('payments.form.receiptNumber', { number: p?.receiptNumber })}</p>
        </FormAlert>
        <h2 className="text-lg font-semibold">{t('payments.details.receiptAllocations')}</h2>
        <AllocationList rows={p?.receiptAllocations ?? []} testId="saved-allocations" showAfter={false} />
        {(saved.lateFeeHints ?? []).map((h) => (
          <FormAlert key={h.billId} tone="info">
            {t('payments.form.lateFeeHint', { number: h.billNumber, amount: formatInr(h.amount ?? '0') })}
          </FormAlert>
        ))}
        <div className="flex flex-wrap gap-3">
          {p?.id && <DownloadPdfButton kind="receipt" id={p.id} />}
          <Link href={`/payments/${p?.id}`} className={buttonVariants()}>
            {t('payments.form.openDetails')}
          </Link>
          <Button
            variant="outline"
            onClick={() => {
              setSaved(null);
              fromTouched.current = false;
              setForm(emptyForm(ownerName));
              setErrors({});
              setKey(newRequestKey());
              setAsked('');
            }}
          >
            {t('payments.form.recordAnother')}
          </Button>
          <Link href={`/dues/${flatId}`} className={buttonVariants({ variant: 'outline' })}>
            {t('payments.form.backToAccount')}
          </Link>
        </div>
      </div>
    );
  }

  const mode = form.mode;
  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <h1 className="text-2xl font-semibold">{t('payments.form.title', { flat: flatLabel })}</h1>
      {account.data && (
        <Card>
          <CardContent className="flex flex-col gap-3 pt-6" data-testid="form-dues">
            <h2 className="font-semibold">{t('payments.form.duesTitle')}</h2>
            <DetailsList
              rows={[
                {
                  key: 'total',
                  label: t('payments.account.totalDues'),
                  value: formatInr(account.data.totalDues ?? '0'),
                  testId: 'form-total-dues',
                },
                {
                  key: 'advance',
                  label: t('payments.account.advance'),
                  value: formatInr(account.data.advance ?? '0'),
                  testId: 'form-advance',
                },
              ]}
            />
            {(account.data.dues ?? []).length === 0 ? (
              <p className="text-muted-foreground text-sm">{t('payments.account.noDues')}</p>
            ) : (
              <OpenDuesList dues={account.data.dues ?? []} />
            )}
          </CardContent>
        </Card>
      )}
      <form
        className="grid gap-4 sm:grid-cols-2"
        noValidate
        onSubmit={(e) => {
          e.preventDefault();
          submit();
        }}
      >
        <TextField
          id="pay-amount"
          label={t('payments.form.amount')}
          inputMode="decimal"
          autoComplete="off"
          value={form.amount}
          error={errors.amount}
          onChange={(e) => set({ amount: e.target.value })}
        />
        <FormField id="pay-mode" label={t('payments.form.mode')} error={errors.mode}>
          {(props) => (
            <NativeSelect
              {...props}
              value={mode}
              onChange={(e) => {
                const next = e.target.value as PaymentFormValues['mode'];
                set({
                  mode: next,
                  ...(next === 'CHEQUE' && form.chequeDate === '' ? { chequeDate: form.receivedOn } : {}),
                });
              }}
            >
              {PAYMENT_MODES.map((m) => (
                <option key={m} value={m}>
                  {t(`payments.mode.${m}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
        <TextField
          id="pay-received-on"
          label={t('payments.form.receivedOn')}
          type="date"
          value={form.receivedOn}
          error={errors.receivedOn}
          onChange={(e) => set({ receivedOn: e.target.value })}
        />
        {(mode === 'UPI' || mode === 'BANK_TRANSFER') && (
          <TextField
            id="pay-reference"
            label={t('payments.form.reference')}
            autoComplete="off"
            value={form.reference}
            error={errors.reference}
            onChange={(e) => set({ reference: e.target.value })}
          />
        )}
        {mode === 'CHEQUE' && (
          <>
            <TextField
              id="pay-cheque-number"
              label={t('payments.form.chequeNumber')}
              inputMode="numeric"
              autoComplete="off"
              value={form.chequeNumber}
              error={errors.chequeNumber}
              onChange={(e) => set({ chequeNumber: e.target.value })}
            />
            <TextField
              id="pay-cheque-date"
              label={t('payments.form.chequeDate')}
              type="date"
              value={form.chequeDate}
              error={errors.chequeDate}
              onChange={(e) => set({ chequeDate: e.target.value })}
            />
            <TextField
              id="pay-bank"
              label={t('payments.form.bankName')}
              autoComplete="off"
              value={form.bankName}
              error={errors.bankName}
              onChange={(e) => set({ bankName: e.target.value })}
            />
          </>
        )}
        <TextField
          id="pay-from"
          label={t('payments.form.receivedFrom')}
          autoComplete="off"
          value={form.receivedFrom}
          error={errors.receivedFrom}
          onChange={(e) => {
            fromTouched.current = true;
            set({ receivedFrom: e.target.value });
          }}
        />
        <TextField
          id="pay-remark"
          label={t('payments.form.remark')}
          autoComplete="off"
          maxLength={200}
          value={form.remark}
          error={errors.remark}
          onChange={(e) => set({ remark: e.target.value })}
        />
        <div className="flex flex-col gap-2 sm:col-span-2">
          {Object.keys(errors).length > 0 && <FormAlert>{t('payments.form.fixErrors')}</FormAlert>}
          {failure !== null &&
            !(
              failure instanceof ApiError && ['VALIDATION_FAILED', 'PAYMENT_REFERENCE_USED'].includes(failure.code)
            ) && <FormAlert>{describeBillingError(failure, t)}</FormAlert>}
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={record.isPending}>
              {record.isPending ? t('payments.form.saving') : t('payments.form.save')}
            </Button>
            <Link href={`/dues/${flatId}`} className={buttonVariants({ variant: 'outline' })}>
              {t('payments.form.cancel')}
            </Link>
          </div>
        </div>
      </form>
      <Card>
        <CardContent className="flex flex-col gap-3 pt-6" data-testid="preview">
          <h2 className="font-semibold">{t('payments.form.previewTitle')}</h2>
          {asked === '' && <p className="text-muted-foreground text-sm">{t('payments.form.previewEmpty')}</p>}
          {asked !== '' && preview.isError && (
            <FormAlert tone="info">{describeFailedRead(preview.error, t, t('payments.form.previewFailed'))}</FormAlert>
          )}
          {asked !== '' && preview.data && (
            <>
              <AllocationList rows={preview.data.allocations ?? []} />
              <p data-testid="preview-dues-after">
                {t('payments.form.duesAfter', { amount: formatInr(preview.data.duesAfter ?? '0') })}
              </p>
              <p data-testid="preview-advance">
                {t('payments.form.advanceAfter', { amount: formatInr(preview.data.advance ?? '0') })}
              </p>
            </>
          )}
        </CardContent>
      </Card>
      <ConfirmDialog
        open={duplicate}
        onOpenChange={setDuplicate}
        title={t('payments.form.duplicateTitle')}
        description={
          failure instanceof ApiError ? describeBillingError(failure, t) : t('errors.PAYMENT_REFERENCE_USED')
        }
        confirmLabel={t('payments.form.duplicateConfirm')}
        cancelLabel={t('payments.form.cancel')}
        onConfirm={() => void send(true)}
      />
    </div>
  );
}
