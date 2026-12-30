import {
  describeError,
  useMyNotificationSettings,
  useUpdateMyNotificationSettings,
  type MyNotificationSettings,
  describeFailedRead,
} from '@hsp/shared/api';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Switch, Text, View } from 'react-native';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-36 on the phone (US-9): my own push and e-mail switches per Category, the inbox as always on, a locked switch (Account) on
 * and disabled with its reason. A change is saved at once. The test message (US-12) is passed in as children.
 */
export function NotificationSettingsSection({ children }: { children?: ReactNode }) {
  const { t } = useTranslation();
  const settings = useMyNotificationSettings(useHspClient());
  if (settings.isPending) return <Text style={styles.muted}>{t('common.loading')}</Text>;
  if (!settings.data)
    return <FormAlert>{describeFailedRead(settings.error, t, t('notificationSettings.loadFailed'))}</FormAlert>;
  return <Settings settings={settings.data}>{children}</Settings>;
}

function Settings({ settings, children }: { settings: MyNotificationSettings; children?: ReactNode }) {
  const { t } = useTranslation();
  const update = useUpdateMyNotificationSettings(useHspClient());
  const change = (category: string, channel: 'PUSH' | 'EMAIL', enabled: boolean) =>
    update.mutate({ preferences: [{ category, channel, enabled }] });
  return (
    <View style={styles.card} testID="notification-settings">
      <Text style={styles.heading}>{t('notificationSettings.title')}</Text>
      <Text style={styles.muted}>{t('notificationSettings.intro')}</Text>
      {update.isError ? (
        <FormAlert>{describeError(update.error, t) || t('notificationSettings.saveFailed')}</FormAlert>
      ) : null}
      {settings.categories.map((c) => {
        const label = t(`notificationCategory.${c.category}`, { defaultValue: c.category });
        return (
          <View key={c.category} style={styles.category}>
            <Text style={styles.value}>{label}</Text>
            <Text style={styles.muted}>
              {t('notificationSettings.inApp')}: {t('notificationSettings.alwaysOn')}
            </Text>
            <SwitchRow
              testID={`switch-${c.category}-PUSH`}
              label={t('notificationSettings.push')}
              aria={t('notificationSettings.switchLabel', { category: label, channel: t('notificationSettings.push') })}
              value={c.push.enabled}
              locked={c.push.locked || update.isPending}
              onChange={(v) => change(c.category, 'PUSH', v)}
            />
            <SwitchRow
              testID={`switch-${c.category}-EMAIL`}
              label={t('notificationSettings.email')}
              aria={t('notificationSettings.switchLabel', {
                category: label,
                channel: t('notificationSettings.email'),
              })}
              value={c.email.enabled}
              locked={c.email.locked || update.isPending}
              onChange={(v) => change(c.category, 'EMAIL', v)}
            />
            {c.push.locked || c.email.locked ? (
              <Text style={styles.muted}>{t('notificationSettings.lockedReason')}</Text>
            ) : null}
          </View>
        );
      })}
      {settings.channels.push === 'NOT_SET_UP' ? (
        <Text style={styles.muted}>{t('notificationSettings.pushNotSetUp')}</Text>
      ) : null}
      {settings.channels.email === 'NOT_SET_UP' ? (
        <Text style={styles.muted}>{t('notificationSettings.emailNotSetUp')}</Text>
      ) : null}
      {!settings.email.confirmed ? (
        <Text style={styles.muted}>{t('notificationSettings.emailNotConfirmed')}</Text>
      ) : null}
      <Text style={styles.muted}>
        {settings.devices === 0
          ? t('notificationSettings.devicesNone')
          : t('notificationSettings.devices', { count: settings.devices })}
      </Text>
      {children}
    </View>
  );
}

function SwitchRow(props: {
  testID: string;
  label: string;
  aria: string;
  value: boolean;
  locked: boolean;
  onChange: (value: boolean) => void;
}) {
  return (
    <View style={styles.switchRow}>
      <Text style={styles.label}>{props.label}</Text>
      <Switch
        testID={props.testID}
        accessibilityLabel={props.aria}
        value={props.value}
        disabled={props.locked}
        onValueChange={props.onChange}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  category: { gap: 6, borderTopWidth: 1, borderTopColor: colors.border, paddingTop: 10 },
  switchRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12 },
  label: { fontSize: 16, color: colors.text, flexShrink: 1 },
  value: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
