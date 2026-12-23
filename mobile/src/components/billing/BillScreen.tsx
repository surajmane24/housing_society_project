import { ApiError, describeError, useBill, useMe, useMyBill } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import {
  billHeading,
  billLineBasis,
  billPaymentLabel,
  formatArea,
  formatDateOnly,
  formatDateTime,
  formatInr,
} from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { BillStatusText } from '@/components/billing/BillStatusText';
import { LateFeeDetails } from '@/components/billing/LateFeeDetails';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-25 on the phone: one bill with its lines and total; no cancel and no print here (design 6.3). `mode="mine"` reads My bills. */
export function BillScreen({ id, mode = 'committee' }: { id: string; mode?: 'committee' | 'mine' }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const mine = mode === 'mine';
  const router = useRouter();
  const me = useMe(client).data;
  // a Treasurer or Society Admin goes from the bill to the account of the flat (AC-6.4)
  const canSeeAccount = !mine && Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));
  const committeeBill = useBill(client, id, !mine);
  const myBill = useMyBill(client, id, mine);
  const query = mine ? myBill : committeeBill;

  if (query.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  const b = query.data;
  if (!b) {
    return (
      <AppScreen>
        <FormAlert>
          {query.error instanceof ApiError && query.error.status === 404
            ? t('billing.bill.notFound')
            : describeError(query.error, t)}
        </FormAlert>
      </AppScreen>
    );
  }
  const s = b.society;
  const address = [s?.addressLine1, s?.addressLine2, s?.locality, [s?.city, s?.pinCode].filter(Boolean).join(' ')]
    .filter(Boolean)
    .join(', ');
  const oneTime = b.kind === 'ONE_TIME';
  const rows = [
    { key: 'number', label: t('billing.bill.number'), value: b.billNumber },
    ...(oneTime ? [{ key: 'title', label: t('billing.bill.head'), value: b.title }] : []),
    {
      key: 'date',
      label: oneTime ? t('billing.bill.chargeDate') : t('billing.bill.date'),
      value: b.billDate ? formatDateOnly(b.billDate) : '',
    },
    { key: 'due', label: t('billing.bill.dueDate'), value: b.dueDate ? formatDateOnly(b.dueDate) : '' },
    { key: 'flat', label: t('billing.bill.flat'), value: b.flatLabel },
    {
      key: 'billedTo',
      label: t('billing.bill.billedTo'),
      value: (b.billedTo ?? []).length > 0 ? (b.billedTo ?? []).join(', ') : t('billing.ownerNotRecorded'),
    },
    { key: 'use', label: t('billing.bill.flatUse'), value: b.flatUse ? t(`structure.flatUse.${b.flatUse}`) : '' },
    {
      key: 'area',
      label: t('billing.bill.area'),
      value: `${b.area ? formatArea(b.area) : ''}${b.areaBasis ? ` (${t(`structure.areaBasis.${b.areaBasis}`)})` : ''}`,
    },
  ];
  return (
    <AppScreen>
      <View style={styles.head}>
        <Text style={styles.society} testID="bill-society">
          {s?.name}
        </Text>
        {address ? <Text style={styles.muted}>{address}</Text> : null}
        {s?.registrationNo ? (
          <Text style={styles.muted}>{t('billing.bill.registration', { no: s.registrationNo })}</Text>
        ) : null}
      </View>
      <Text style={styles.title} accessibilityRole="header">
        {billHeading(t, b)}
      </Text>
      <BillStatusText status={b.status} />
      <DetailsList rows={rows} />
      <View style={styles.lines} testID="bill-lines">
        {(b.lines ?? []).map((l) => (
          <View key={l.lineNo} style={styles.line} testID={`bill-line-${l.lineNo}`}>
            <View style={styles.lineText}>
              <Text style={styles.lineName}>{l.source === 'PENALTY' ? t('billing.bill.lateFeeLine') : l.headName}</Text>
              {l.source === 'PENALTY' ? null : <Text style={styles.muted}>{billLineBasis(l, t('billing.fixed'))}</Text>}
            </View>
            <Text style={styles.amount}>{formatInr(l.amount ?? '0')}</Text>
          </View>
        ))}
        <View style={styles.line}>
          <Text style={styles.lineName}>{t('billing.bill.total')}</Text>
          <Text style={styles.amount} testID="bill-total">
            {formatInr(b.total ?? '0')}
          </Text>
        </View>
      </View>
      <LateFeeDetails bill={b} />
      {b.settlement ? (
        <View style={styles.settlement} testID="bill-settlement">
          <Text style={styles.lineName}>{t('billing.settlement.settlement')}</Text>
          <Text style={styles.value}>
            {billPaymentLabel(t, b.settlement.paymentStatus, b.settlement.overdue)} ·{' '}
            {t('billing.settlement.outstanding', { amount: formatInr(b.settlement.outstanding ?? '0') })}
          </Text>
          {(b.settlement.allocations ?? []).map((a) => (
            <Text key={`${a.paymentId ?? 'advance'}-${a.receivedOn}`} style={styles.muted}>
              {a.source === 'PAYMENT'
                ? t('billing.settlement.paidBy', {
                    number: a.receiptNumber,
                    date: a.receivedOn ? formatDateOnly(a.receivedOn) : '',
                    amount: formatInr(a.amount ?? '0'),
                  })
                : t('billing.settlement.fromAdvance', {
                    date: a.receivedOn ? formatDateOnly(a.receivedOn) : '',
                    amount: formatInr(a.amount ?? '0'),
                  })}
            </Text>
          ))}
          {b.settlement.earlierPayments ? (
            <Text style={styles.muted}>
              {t('billing.settlement.sum', { amount: formatInr(b.settlement.earlierPayments) })}
            </Text>
          ) : null}
        </View>
      ) : null}
      {b.description ? (
        <View>
          <Text style={styles.muted}>{t('billing.bill.description')}</Text>
          <Text style={styles.value} testID="bill-description">
            {b.description}
          </Text>
        </View>
      ) : null}
      {b.note ? (
        <View>
          <Text style={styles.muted}>{t('billing.bill.note')}</Text>
          <Text style={styles.value} testID="bill-note">
            {b.note}
          </Text>
        </View>
      ) : null}
      <DownloadPdfButton kind="bill" id={id} mine={mine} />
      {canSeeAccount && b.flatId ? (
        <Button
          testID="bill-account"
          variant="outline"
          label={t('billing.settlement.account')}
          onPress={() => router.push(`/dues/${b.flatId}`)}
        />
      ) : null}
      {b.status === 'CANCELLED' ? (
        <FormAlert>
          {[
            t('billing.bill.cancelledTitle'),
            `${t('billing.bill.cancelledReason')}: ${b.cancelReason ?? ''}`,
            `${t('billing.bill.cancelledBy')}: ${b.cancelledByName ?? ''}${b.cancelledAt ? `, ${formatDateTime(b.cancelledAt)}` : ''}`,
          ].join('\n')}
        </FormAlert>
      ) : null}
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  head: { gap: 2, alignItems: 'center' },
  society: { fontSize: 18, fontWeight: '600', color: colors.text, textAlign: 'center' },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  lines: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 12 },
  line: { flexDirection: 'row', justifyContent: 'space-between', gap: 12 },
  lineText: { flexShrink: 1, minWidth: 0, gap: 2 },
  lineName: { fontSize: 16, fontWeight: '500', color: colors.text, flexShrink: 1, minWidth: 0 },
  amount: { fontSize: 16, fontWeight: '600', color: colors.text },
  value: { fontSize: 16, color: colors.text },
  settlement: { gap: 4 },
});
