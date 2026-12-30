import {
  ApiError,
  describeError,
  newRequestKey,
  useFlatReminderPreview,
  useSendFlatReminder,
  type ReminderSent,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatDateTime, formatInr, reminderBlockedText, reminderChannelText } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-40 on the phone (F-010 US-14): sends the dues reminder of one flat through HSP. Same content and rules as the web dialog: who gets
 * it on which channel and why not, the English text, the last reminder, why it cannot be sent now. A new request key on every open.
 */
export function SendReminderSheet({ flatId, flatLabel }: { flatId: string; flatLabel: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [open, setOpen] = useState(false);
  const [requestKey, setRequestKey] = useState(() => newRequestKey());
  const [sent, setSent] = useState<ReminderSent | null>(null);
  const preview = useFlatReminderPreview(client, flatId, open);
  const send = useSendFlatReminder(client);

  if (!open) {
    return (
      <Button
        testID="send-reminder-open"
        variant="outline"
        label={t('sendReminder.action')}
        onPress={() => {
          setRequestKey(newRequestKey());
          setSent(null);
          send.reset();
          setOpen(true);
        }}
      />
    );
  }

  const p = preview.data;
  const blocked = p ? reminderBlockedText(t, p) : null;
  const quiet = send.error instanceof ApiError && (send.error.status === 429 || send.error.status === 409);
  const submit = () =>
    send.mutate(
      { flatId, requestKey },
      {
        onSuccess: (r) => setSent(r),
        onError: (e) => {
          if (e instanceof ApiError && (e.status === 429 || e.status === 409)) void preview.refetch();
        },
      },
    );

  return (
    <View style={styles.box} testID="send-reminder-sheet">
      <Text style={styles.title}>{t('sendReminder.title', { flat: flatLabel })}</Text>
      {preview.isPending ? <Text style={styles.muted}>{t('common.loading')}</Text> : null}
      {preview.isError ? (
        <FormAlert>{describeFailedRead(preview.error, t, t('sendReminder.loadFailed'))}</FormAlert>
      ) : null}
      {p ? (
        <>
          <Text style={styles.muted} testID="send-reminder-figures">
            {t('sendReminder.figures', {
              total: formatInr(p.totalDues ?? '0'),
              overdue: formatInr(p.overdueAmount ?? '0'),
            })}
          </Text>
          {sent ? (
            <Text style={styles.strong} testID="send-reminder-sent" accessibilityLiveRegion="polite">
              {t('sendReminder.sent', { count: sent.recipients })}
            </Text>
          ) : (
            <>
              {(p.recipients ?? []).length > 0 ? (
                <View testID="send-reminder-recipients" style={styles.list}>
                  <Text style={styles.strong}>{t('sendReminder.willBeSentTo')}</Text>
                  {(p.recipients ?? []).map((r, i) => (
                    <View key={i}>
                      <Text style={styles.text}>
                        {r.name} · {t(`sendReminder.relation.${r.relation}`)}
                      </Text>
                      <Text style={styles.muted}>
                        {[
                          reminderChannelText(t, 'inbox', { willSend: r.inApp }),
                          reminderChannelText(t, 'push', r.push),
                          reminderChannelText(t, 'email', r.email),
                        ].join(' · ')}
                      </Text>
                    </View>
                  ))}
                </View>
              ) : null}
              {p.textEn ? (
                <>
                  <Text style={styles.strong}>{t('sendReminder.textTitle')}</Text>
                  <Text style={styles.text} testID="send-reminder-text">
                    {p.textEn}
                  </Text>
                  <Text style={styles.muted}>{t('sendReminder.note')}</Text>
                </>
              ) : null}
              <Text style={styles.muted} testID="send-reminder-last">
                {p.lastReminder
                  ? t('sendReminder.last', { at: formatDateTime(p.lastReminder.at), count: p.lastReminder.recipients })
                  : t('sendReminder.lastNone')}
              </Text>
              {blocked ? <FormAlert>{blocked}</FormAlert> : null}
              {send.error && !quiet ? <FormAlert>{describeError(send.error, t)}</FormAlert> : null}
              <Button
                testID="send-reminder-confirm"
                label={send.isPending ? t('sendReminder.sending') : t('sendReminder.confirm')}
                disabled={!p.canSend || send.isPending}
                onPress={submit}
              />
            </>
          )}
        </>
      ) : null}
      <Button
        testID="send-reminder-close"
        variant="outline"
        label={t('sendReminder.cancel')}
        onPress={() => setOpen(false)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 10 },
  title: { fontSize: 16, fontWeight: '600', color: colors.text },
  strong: { fontSize: 15, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  text: { fontSize: 15, color: colors.text },
  list: { gap: 6 },
});
