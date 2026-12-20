import { usePayments } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { pageCount } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const SIZE = 10;

/**
 * The payments of one flat on its account, newest receipt first, reversed ones included with their status, each opening its receipt (AC-9.4).
 * The same query as the payments list (the flat is the filter); more than {@link SIZE} payments are shown on pages with Previous and Next.
 */
export function FlatPayments({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const router = useRouter();
  const [page, setPage] = useState(0);
  const payments = usePayments(useHspClient(), { flatId, page, size: SIZE, sort: 'receiptNumber,desc' });
  const items = payments.data?.items ?? [];
  const total = payments.data?.totalItems ?? 0;
  const pages = pageCount(total, SIZE);
  return (
    <View style={styles.box} testID="flat-payments">
      <Text style={styles.heading}>{t('payments.account.paymentsTitle')}</Text>
      {payments.isPending ? <Text style={styles.muted}>{t('common.loading')}</Text> : null}
      {!payments.isPending && items.length === 0 ? (
        <Text style={styles.muted}>{t('payments.account.noPayments')}</Text>
      ) : null}
      {items.map((p) => (
        <Pressable
          key={p.id}
          testID={`flat-payment-${p.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('payments.open', { number: p.receiptNumber })}
          onPress={() => router.push(`/payments/${p.id}`)}
          style={styles.row}
        >
          <View style={styles.top}>
            <Text style={styles.name}>{p.receiptNumber}</Text>
            <Text style={styles.name}>{formatInr(p.amount ?? '0')}</Text>
          </View>
          <Text style={p.status === 'REVERSED' ? styles.reversed : styles.muted}>
            {[
              p.receivedOn ? formatDateOnly(p.receivedOn) : '',
              p.mode ? t(`payments.mode.${p.mode}`) : '',
              p.status ? t(`payments.status.${p.status}`) : '',
            ]
              .filter(Boolean)
              .join(' · ')}
          </Text>
        </Pressable>
      ))}
      {total > SIZE ? (
        <View style={styles.pager}>
          <Button
            testID="flat-payments-previous"
            variant="outline"
            label={t('common.previous')}
            disabled={page <= 0}
            onPress={() => setPage(page - 1)}
          />
          <Text style={styles.muted}>{t('common.pageOf', { page: page + 1, pages })}</Text>
          <Button
            testID="flat-payments-next"
            variant="outline"
            label={t('common.next')}
            disabled={page + 1 >= pages}
            onPress={() => setPage(page + 1)}
          />
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { gap: 8 },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  reversed: { color: colors.danger, fontSize: 14 },
  name: { color: colors.text, fontSize: 16, fontWeight: '600' },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  top: { flexDirection: 'row', justifyContent: 'space-between' },
  pager: { gap: 8 },
});
