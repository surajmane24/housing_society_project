import { ApiError, describeError, useMyPayment, usePayment } from '@hsp/shared/api';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { AllocationRows } from '@/components/payments/AllocationRows';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-31 on the phone: one receipt with its two lists, "On this receipt" (never changes) and "Where the money is now". Reversing a
 * payment is a web-only step (design 6.2), so there is no button here.
 */
export function PaymentScreen({ id, scope = 'all' }: { id: string; scope?: 'all' | 'own' }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const own = scope === 'own';
  const committeeQuery = usePayment(client, id, !own);
  const ownQuery = useMyPayment(client, id, own);
  const query = own ? ownQuery : committeeQuery;
  if (query.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  const p = query.data;
  if (!p) {
    return (
      <AppScreen>
        <FormAlert>
          {query.error instanceof ApiError && query.error.status === 404
            ? t('payments.details.loadFailed')
            : describeError(query.error, t)}
        </FormAlert>
      </AppScreen>
    );
  }
  const rows = [
    { key: 'flat', label: t('payments.details.flat'), value: p.flatLabel },
    { key: 'amount', label: t('payments.details.amount'), value: formatInr(p.amount ?? '0') },
    { key: 'mode', label: t('payments.details.mode'), value: p.mode ? t(`payments.mode.${p.mode}`) : '' },
    {
      key: 'receivedOn',
      label: t('payments.details.receivedOn'),
      value: p.receivedOn ? formatDateOnly(p.receivedOn) : '',
    },
    ...(p.reference ? [{ key: 'reference', label: t('payments.details.reference'), value: p.reference }] : []),
    ...(p.chequeNumber ? [{ key: 'cn', label: t('payments.details.chequeNumber'), value: p.chequeNumber }] : []),
    ...(p.chequeDate
      ? [{ key: 'cd', label: t('payments.details.chequeDate'), value: formatDateOnly(p.chequeDate) }]
      : []),
    ...(p.bankName ? [{ key: 'bank', label: t('payments.details.bank'), value: p.bankName }] : []),
    { key: 'from', label: t('payments.details.receivedFrom'), value: p.receivedFrom },
    ...(p.remark ? [{ key: 'remark', label: t('payments.details.remark'), value: p.remark }] : []),
    { key: 'status', label: t('payments.details.status'), value: p.status ? t(`payments.status.${p.status}`) : '' },
  ];
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header" testID="receipt-title">
        {t('payments.details.title', { number: p.receiptNumber })}
      </Text>
      {p.status === 'REVERSED' && p.reversal ? (
        <FormAlert>
          {[
            t('payments.details.reversed', {
              date: p.reversal.reversedAt ? formatDateTime(p.reversal.reversedAt) : '',
              name: p.reversal.reversedByName ?? '',
            }),
            p.reversal.kind ? t(`payments.details.reversedKind.${p.reversal.kind}`) : '',
            t('payments.details.reversedReason', { reason: p.reversal.reason }),
          ].join('\n')}
        </FormAlert>
      ) : null}
      <DetailsList rows={rows} />
      <View style={styles.block}>
        <Text style={styles.heading}>{t('payments.details.receiptAllocations')}</Text>
        <Text style={styles.muted}>{t('payments.details.receiptAllocationsHint')}</Text>
        <AllocationRows rows={p.receiptAllocations ?? []} testID="receipt-allocations" showAfter={false} />
      </View>
      {own ? null : (
        <View style={styles.block}>
          <Text style={styles.heading}>{t('payments.details.currentUse')}</Text>
          <Text style={styles.muted}>{t('payments.details.currentUseHint')}</Text>
          {(p.currentUse ?? []).length === 0 ? (
            <Text testID="current-use-empty">{t('payments.details.nothingNow')}</Text>
          ) : (
            <AllocationRows rows={p.currentUse ?? []} testID="current-use" showAfter={false} />
          )}
        </View>
      )}
      <DownloadPdfButton kind="receipt" id={id} mine={own} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  block: { gap: 6 },
});
