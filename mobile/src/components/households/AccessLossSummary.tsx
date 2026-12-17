import { describeError, useEndPreview, type EndPreviewInput } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** "These people lose access to HSP" before a transfer, a move-out or an end (S-15): asked from the server, nothing is saved. */
export function AccessLossSummary({ flatId, input }: { flatId: string; input: EndPreviewInput | null }) {
  const { t } = useTranslation();
  const preview = useEndPreview(useHspClient(), flatId, input);
  if (!input) return null;
  if (preview.isPending) return <Text style={styles.muted}>{t('households.access.loading')}</Text>;
  if (!preview.data)
    return <FormAlert>{preview.error ? describeError(preview.error, t) : t('households.access.loadFailed')}</FormAlert>;
  const losing = preview.data.losingAccess;
  return (
    <View style={styles.box} testID="access-loss">
      {losing.length === 0 ? (
        <Text>{t('households.access.none')}</Text>
      ) : (
        <>
          <Text style={styles.title}>{t('households.access.loseTitle')}</Text>
          {losing.map((p) => (
            <Text key={p.memberId}>{`• ${p.name}`}</Text>
          ))}
          <Text style={styles.muted}>{t('households.access.loseText')}</Text>
        </>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 12, gap: 4 },
  title: { fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
