import { useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { useHspClient } from '@/providers';

/** A small switch between the lists of billing on the phone: Bills, Dues and Payments (design 6.2). Payments only with DUES_VIEW. */
export function BillingNav({ current }: { current: 'bills' | 'dues' | 'payments' }) {
  const { t } = useTranslation();
  const router = useRouter();
  const me = useMe(useHspClient()).data;
  const dues = Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));
  if (!dues) return null;
  return (
    <View style={styles.row} testID="billing-nav">
      <Button
        testID="nav-bills"
        label={t('billing.tabs.bills')}
        variant={current === 'bills' ? 'primary' : 'outline'}
        onPress={() => router.replace('/bills')}
      />
      <Button
        testID="nav-dues"
        label={t('billing.tabs.dues')}
        variant={current === 'dues' ? 'primary' : 'outline'}
        onPress={() => router.replace('/dues')}
      />
      <Button
        testID="nav-payments"
        label={t('billing.tabs.payments')}
        variant={current === 'payments' ? 'primary' : 'outline'}
        onPress={() => router.replace('/payments')}
      />
    </View>
  );
}

const styles = StyleSheet.create({ row: { flexDirection: 'row', gap: 8, flexWrap: 'wrap' } });
