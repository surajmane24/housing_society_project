import { describeError, useMyDues } from '@hsp/shared/api';
import { formatInr } from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { OpenDueRows } from '@/components/payments/AllocationRows';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-33 on the phone: what my flats owe (F-005 US-15). An owner sees total, overdue, advance, opening dues and the open dues; a tenant
 * only the bills of his time. The server decides what is shown; this screen draws it and leads to My payments.
 */
export function MyDuesScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const dues = useMyDues(useHspClient());
  if (dues.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!dues.data) {
    return (
      <AppScreen>
        <FormAlert>{describeError(dues.error, t) || t('myDues.loadFailed')}</FormAlert>
      </AppScreen>
    );
  }
  const flats = dues.data.flats ?? [];
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('myDues.title')}
      </Text>
      {flats.length === 0 ? <Text>{t('myDues.noFlat')}</Text> : null}
      {flats.map((f) => {
        const owner = f.relation === 'OWNER';
        return (
          <View key={f.flatId} style={styles.card} testID={`my-dues-${f.flatLabel}`}>
            <Text style={styles.heading}>
              {t('myDues.flatTitle', { flat: f.flatLabel })} · {owner ? t('myDues.ownerTag') : t('myDues.tenantTag')}
            </Text>
            <DetailsList
              rows={[
                { key: 'total', label: t('myDues.totalDues'), value: formatInr(f.totalDues ?? '0') },
                { key: 'overdue', label: t('myDues.overdue'), value: formatInr(f.overdueAmount ?? '0') },
                ...(typeof f.advance === 'string'
                  ? [{ key: 'advance', label: t('myDues.advance'), value: formatInr(f.advance) }]
                  : []),
                ...(typeof f.openingDues === 'string'
                  ? [{ key: 'opening', label: t('myDues.openingDues'), value: formatInr(f.openingDues) }]
                  : []),
              ]}
            />
            {(f.dues ?? []).length === 0 ? (
              <Text testID="my-no-dues">{t('myDues.noDues')}</Text>
            ) : (
              <OpenDueRows dues={f.dues ?? []} onOpenBill={(id) => router.push(`/my-bills/${id}`)} />
            )}
            <Text style={styles.muted}>{owner ? t('myDues.ownerNote') : t('myDues.tenantNote')}</Text>
          </View>
        );
      })}
      <Button testID="open-my-payments" label={t('myDues.paymentsTitle')} onPress={() => router.push('/my-payments')} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 10 },
});
