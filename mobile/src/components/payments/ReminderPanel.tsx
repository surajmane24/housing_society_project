import type { FlatAccount } from '@hsp/shared/api';
import { buildReminderText } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Share, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { LanguageChoice } from '@/components/form/LanguageChoice';
import { colors } from '@/theme';

type Code = 'en' | 'hi' | 'mr';

/**
 * The reminder text of a flat on the phone (F-005 US-17): choose the language, read the text and open the share sheet. HSP sends nothing
 * and says so (AC-17.2). Not offered for a flat without dues (AC-17.3).
 */
export function ReminderPanel({ account }: { account: FlatAccount }) {
  const { t, i18n } = useTranslation();
  const [open, setOpen] = useState(false);
  const [lang, setLang] = useState<Code>(
    i18n.language.startsWith('hi') ? 'hi' : i18n.language.startsWith('mr') ? 'mr' : 'en',
  );
  if (Number(account.totalDues ?? 0) <= 0) return null;
  if (!open)
    return (
      <Button testID="reminder-open" variant="outline" label={t('reminder.action')} onPress={() => setOpen(true)} />
    );
  const text = buildReminderText(i18n.getFixedT(lang), account);
  return (
    <View style={styles.box} testID="reminder-panel">
      <Text style={styles.title}>{t('reminder.title', { flat: account.flatLabel })}</Text>
      <Text style={styles.muted}>{t('reminder.notSent')}</Text>
      <LanguageChoice value={lang} onChange={(c) => setLang(c as Code)} />
      <Text style={styles.text} testID="reminder-text">
        {text}
      </Text>
      <Button testID="reminder-share" label={t('reminder.share')} onPress={() => void Share.share({ message: text })} />
      <Button testID="reminder-close" variant="outline" label={t('reminder.close')} onPress={() => setOpen(false)} />
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 10 },
  title: { fontSize: 16, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  text: { fontSize: 15, color: colors.text },
});
