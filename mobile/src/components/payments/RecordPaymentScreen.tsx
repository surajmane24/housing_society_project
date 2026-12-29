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
import { useRouter } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { DateField } from '@/components/households/DateField';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { AllocationRows, OpenDueRows } from '@/components/payments/AllocationRows';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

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
 * S-29 on the phone: the same form, the same shared rules and the same one-key rule as the web (D-3). The key is made when the form
 * opens and kept for every try until a payment is saved; the preview is asked 300 ms after the last change; a failed save keeps
 * every value; a used reference asks first and then sends the same key with the confirmation.
 */
export function RecordPaymentScreen({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const account = useFlatAccount(client, flatId);
  const record = useRecordPayment(client);
  const [key, setKey] = useState(() => newRequestKey());
  const [form, setForm] = useState<PaymentFormValues>(emptyForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [saved, setSaved] = useState<PaymentResult | null>(null);
  const [asked, setAsked] = useState('');

  useEffect(() => {
    const id = setTimeout(() => setAsked(AMOUNT.test(form.amount.trim()) ? form.amount.trim() : ''), 300);
    return () => clearTimeout(id);
  }, [form.amount]);
  const preview = usePaymentPreview(client, flatId, asked, asked !== '' && saved === null);
  const set = (patch: Partial<PaymentFormValues>) => setForm((f) => ({ ...f, ...patch }));
  const ownerName = account.data?.primaryOwnerName ?? '';
  // "Received from" starts with the primary owner (AC-3.1); a late answer never overwrites what was typed.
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
        confirmAction({
          title: t('payments.form.duplicateTitle'),
          text: describeBillingError(error, t),
          confirmLabel: t('payments.form.duplicateConfirm'),
          cancelLabel: t('payments.form.cancel'),
          onConfirm: () => void send(true),
        });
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
    setErrors(Object.fromEntries(Object.entries(found).map(([k, v]) => [k, t(v)])));
    if (Object.keys(found).length > 0) return;
    void send(false);
  };

  if (saved) {
    const p = saved.payment;
    return (
      <AppScreen>
        <FormAlert tone="info">{`${t('payments.form.saved')}\n${t('payments.form.receiptNumber', { number: p?.receiptNumber })}`}</FormAlert>
        <Text style={styles.heading}>{t('payments.details.receiptAllocations')}</Text>
        <AllocationRows rows={p?.receiptAllocations ?? []} testID="saved-allocations" showAfter={false} />
        {(saved.lateFeeHints ?? []).map((h) => (
          <FormAlert key={h.billId} tone="info">
            {t('payments.form.lateFeeHint', { number: h.billNumber, amount: formatInr(h.amount ?? '0') })}
          </FormAlert>
        ))}
        {p?.id ? <DownloadPdfButton kind="receipt" id={p.id} /> : null}
        <Button
          testID="open-details"
          label={t('payments.form.openDetails')}
          onPress={() => router.replace(`/payments/${p?.id}`)}
        />
        <Button
          testID="record-another"
          variant="outline"
          label={t('payments.form.recordAnother')}
          onPress={() => {
            setSaved(null);
            fromTouched.current = false;
            setForm(emptyForm(ownerName));
            setErrors({});
            setKey(newRequestKey());
            setAsked('');
          }}
        />
        <Button
          testID="back-to-account"
          variant="outline"
          label={t('payments.form.backToAccount')}
          onPress={() => router.replace(`/dues/${flatId}`)}
        />
      </AppScreen>
    );
  }

  const mode = form.mode;
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('payments.form.title', { flat: account.data?.flatLabel ?? '' })}
      </Text>
      {account.data ? (
        <View style={styles.preview} testID="form-dues">
          <Text style={styles.heading}>{t('payments.form.duesTitle')}</Text>
          <DetailsList
            rows={[
              { key: 'total', label: t('payments.account.totalDues'), value: formatInr(account.data.totalDues ?? '0') },
              { key: 'advance', label: t('payments.account.advance'), value: formatInr(account.data.advance ?? '0') },
            ]}
          />
          {(account.data.dues ?? []).length === 0 ? (
            <Text style={styles.muted}>{t('payments.account.noDues')}</Text>
          ) : (
            <OpenDueRows dues={account.data.dues ?? []} />
          )}
        </View>
      ) : null}
      <TextField
        testID="pay-amount"
        label={t('payments.form.amount')}
        keyboardType="decimal-pad"
        value={form.amount}
        onChangeText={(v) => set({ amount: v })}
        error={errors.amount}
      />
      <ChoiceField
        testID="pay-mode"
        label={t('payments.form.mode')}
        options={PAYMENT_MODES.map((m) => ({ value: m, label: t(`payments.mode.${m}`) }))}
        value={mode}
        onChange={(v) => {
          const next = v as PaymentFormValues['mode'];
          set({ mode: next, ...(next === 'CHEQUE' && form.chequeDate === '' ? { chequeDate: form.receivedOn } : {}) });
        }}
        changeLabel={t('common.change')}
        chooseLabel={t('common.change')}
      />
      <DateField
        testID="pay-received-on"
        label={t('payments.form.receivedOn')}
        value={form.receivedOn}
        onChange={(v) => set({ receivedOn: v })}
        error={errors.receivedOn}
      />
      {mode === 'UPI' || mode === 'BANK_TRANSFER' ? (
        <TextField
          testID="pay-reference"
          label={t('payments.form.reference')}
          autoCapitalize="characters"
          autoCorrect={false}
          value={form.reference}
          onChangeText={(v) => set({ reference: v })}
          error={errors.reference}
        />
      ) : null}
      {mode === 'CHEQUE' ? (
        <>
          <TextField
            testID="pay-cheque-number"
            label={t('payments.form.chequeNumber')}
            keyboardType="number-pad"
            maxLength={6}
            value={form.chequeNumber}
            onChangeText={(v) => set({ chequeNumber: v })}
            error={errors.chequeNumber}
          />
          <DateField
            testID="pay-cheque-date"
            label={t('payments.form.chequeDate')}
            value={form.chequeDate}
            onChange={(v) => set({ chequeDate: v })}
            error={errors.chequeDate}
          />
          <TextField
            testID="pay-bank"
            label={t('payments.form.bankName')}
            value={form.bankName}
            onChangeText={(v) => set({ bankName: v })}
            error={errors.bankName}
          />
        </>
      ) : null}
      <TextField
        testID="pay-from"
        label={t('payments.form.receivedFrom')}
        value={form.receivedFrom}
        onChangeText={(v) => {
          fromTouched.current = true;
          set({ receivedFrom: v });
        }}
        error={errors.receivedFrom}
      />
      <TextField
        testID="pay-remark"
        label={t('payments.form.remark')}
        maxLength={200}
        value={form.remark}
        onChangeText={(v) => set({ remark: v })}
        error={errors.remark}
      />
      {Object.keys(errors).length > 0 ? <FormAlert>{t('payments.form.fixErrors')}</FormAlert> : null}
      {failure !== null &&
      !(failure instanceof ApiError && ['VALIDATION_FAILED', 'PAYMENT_REFERENCE_USED'].includes(failure.code)) ? (
        <FormAlert>{describeBillingError(failure, t)}</FormAlert>
      ) : null}
      <Button
        testID="pay-save"
        label={record.isPending ? t('payments.form.saving') : t('payments.form.save')}
        disabled={record.isPending}
        onPress={submit}
      />
      <View style={styles.preview} testID="preview">
        <Text style={styles.heading}>{t('payments.form.previewTitle')}</Text>
        {asked === '' ? <Text style={styles.muted}>{t('payments.form.previewEmpty')}</Text> : null}
        {asked !== '' && preview.isError ? (
          <FormAlert tone="info">{describeFailedRead(preview.error, t, t('payments.form.previewFailed'))}</FormAlert>
        ) : null}
        {asked !== '' && preview.data ? (
          <>
            <AllocationRows rows={preview.data.allocations ?? []} />
            <Text testID="preview-dues-after">
              {t('payments.form.duesAfter', { amount: formatInr(preview.data.duesAfter ?? '0') })}
            </Text>
            <Text testID="preview-advance">
              {t('payments.form.advanceAfter', { amount: formatInr(preview.data.advance ?? '0') })}
            </Text>
          </>
        ) : null}
      </View>
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  preview: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 8 },
});
