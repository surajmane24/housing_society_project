import { useHandlerStep, type HandlerComplaint } from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { INTERNAL_LOOK } from './ComplaintTimeline';
import { EntryForm } from './EntryForm';

type Kind = 'NOTE' | 'REPLY';

/**
 * Where a handler writes (AC-10.3, AC-10.4). "Internal note" is chosen at the start and again after every text that was sent, so a text typed without
 * a choice never reaches the resident. Who will read it stands in the choice, under the text and on the button.
 */
export function HandlerEntryBox({ complaint: c }: { complaint: Pick<HandlerComplaint, 'id' | 'actions'> }) {
  const { t } = useTranslation();
  const step = useHandlerStep(useHspClient(), c.id);
  const [kind, setKind] = useState<Kind>('NOTE');
  const [sent, setSent] = useState<{ count: number; kind: Kind }>({ count: 0, kind: 'NOTE' });
  const isNote = kind === 'NOTE';
  if (!c.actions.note && !c.actions.reply) return null;
  const look = { NOTE: INTERNAL_LOOK, REPLY: styles.reply };
  return (
    <View style={[styles.box, look[kind]]} testID="entry-box">
      <EntryForm
        key={sent.count}
        testID="entry"
        title={t('complaints.entry.title')}
        label={t(isNote ? 'complaints.entry.noteText' : 'complaints.entry.replyText')}
        hint={t(isNote ? 'complaints.entry.noteHint' : 'complaints.entry.replyHint')}
        button={t(isNote ? 'complaints.entry.saveNote' : 'complaints.entry.sendReply')}
        closed={isNote ? !c.actions.note : !c.actions.reply}
        onSend={async (entry) => {
          await step.mutateAsync({ step: 'entry', kind, ...entry });
          setKind('NOTE');
          setSent(({ count }) => ({ count: count + 1, kind }));
        }}
      >
        <Text style={styles.who}>{t('complaints.entry.who')}</Text>
        {(['NOTE', 'REPLY'] as const).map((k) => {
          const checked = kind === k;
          const impossible = k === 'REPLY' && !c.actions.reply;
          const name = t(k === 'NOTE' ? 'complaints.entry.note' : 'complaints.entry.reply');
          const reader = impossible
            ? t('errors.COMPLAINT_CLOSED')
            : t(k === 'NOTE' ? 'complaints.entry.noteHint' : 'complaints.entry.replyHint');
          const disabled = impossible || step.isPending;
          return (
            <Pressable
              key={k}
              testID={`entry-${k}`}
              accessibilityRole="radio"
              accessibilityLabel={`${name}. ${reader}`}
              accessibilityState={{ checked, disabled }}
              disabled={disabled}
              onPress={() => setKind(k)}
              style={[styles.choice, checked && look[k]]}
            >
              <Text style={styles.name}>{`${checked ? '●' : '○'} ${name}`}</Text>
              <Text style={styles.text}>{reader}</Text>
            </Pressable>
          );
        })}
      </EntryForm>
      {sent.count > 0 ? (
        <FormAlert tone="info">
          {t(sent.kind === 'NOTE' ? 'complaints.entry.noteSaved' : 'complaints.entry.replySent')}
        </FormAlert>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 2, borderRadius: 12, padding: 16, gap: 12 },
  reply: { borderColor: colors.primary, borderStyle: 'solid', backgroundColor: colors.surface },
  who: { fontSize: 14, fontWeight: '500', color: colors.text },
  choice: { borderWidth: 2, borderColor: colors.border, borderRadius: 8, padding: 12, gap: 4 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text },
  text: { fontSize: 14, color: colors.text },
});
