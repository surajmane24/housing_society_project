import { fileProblemText } from '@hsp/shared/format';
import type { FileLimits } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { Image, Linking, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { chooseAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { colors } from '@/theme';
import type { usePhotoUploads } from './usePhotoUploads';

/**
 * "Add photo" with the camera or the gallery, and what was added: a small picture, "Uploading…" or the reason of a failure with "Try again", and
 * "Remove" (the phone twin of the web `FileUploadList`). `photos` is what `usePhotoUploads` gives.
 */
export function PhotoUploadList({
  testID,
  hint,
  limits,
  photos,
  problemText,
  error,
  disabled = false,
  onChange,
}: {
  testID: string;
  hint: string;
  limits: FileLimits;
  photos: ReturnType<typeof usePhotoUploads>;
  /** Other words of the feature for a problem; the usual ones where it gives none. */
  problemText?: (problem: unknown) => string | undefined;
  error?: string | undefined;
  disabled?: boolean;
  onChange?: () => void;
}) {
  const { t } = useTranslation();
  const texts = { maxFiles: limits.maxFiles, maxMegabytes: limits.maxBytes / 1024 / 1024 };
  const { pickFailure } = photos;
  const add = (source: 'camera' | 'gallery') => {
    onChange?.();
    void photos.add(source);
  };
  return (
    <View style={styles.all} testID={testID}>
      {photos.full ? (
        <Text style={styles.muted} testID={`${testID}-full`}>
          {fileProblemText('TOO_MANY', t, texts)}
        </Text>
      ) : (
        <Button
          testID={`${testID}-add`}
          variant="outline"
          label={t('files.phone.add')}
          disabled={disabled}
          onPress={() =>
            chooseAction({
              title: t('files.phone.add'),
              choices: [
                { label: t('files.phone.take'), onPress: () => add('camera') },
                { label: t('files.phone.choose'), onPress: () => add('gallery') },
              ],
              cancelLabel: t('common.cancel'),
            })
          }
        />
      )}
      <Text style={styles.muted}>{hint}</Text>
      {pickFailure?.reason === 'refused' ? (
        <View style={styles.all} testID={`${testID}-camera-refused`}>
          <FormAlert tone="info">
            {`${t('files.phone.cameraWhy')} ${t(pickFailure.canAskAgain ? 'files.phone.cameraAsk' : 'files.phone.cameraSettings')}`}
          </FormAlert>
          {pickFailure.canAskAgain ? null : (
            <Button
              testID={`${testID}-settings`}
              variant="outline"
              label={t('files.phone.openSettings')}
              onPress={() => void Linking.openSettings()}
            />
          )}
        </View>
      ) : null}
      {pickFailure?.reason === 'notOpened' ? <FormAlert>{t('files.phone.notOpened')}</FormAlert> : null}
      {error ? <FormAlert>{error}</FormAlert> : null}
      {photos.items.map((item, index) => {
        const name = t('files.picture', { number: index + 1 });
        return (
          <View key={item.key} style={styles.item} testID={`${testID}-item-${index + 1}`}>
            <View style={styles.row}>
              {item.preview ? (
                <Image source={{ uri: item.preview }} style={styles.picture} accessibilityLabel={name} />
              ) : (
                <View style={[styles.picture, styles.noPicture]} />
              )}
              <View style={styles.words}>
                <Text style={styles.name}>{name}</Text>
                {item.problem ? (
                  <Text style={styles.error} accessibilityRole="alert">
                    {problemText?.(item.problem) ?? fileProblemText(item.problem, t, texts)}
                  </Text>
                ) : item.id ? null : (
                  <Text style={styles.muted} accessibilityRole="progressbar">
                    {t('files.uploading')}
                  </Text>
                )}
                {item.problem && photos.saveRefused ? (
                  <Text style={[styles.error, styles.strong]} accessibilityRole="alert">
                    {t('files.notUploaded')}
                  </Text>
                ) : null}
              </View>
            </View>
            {item.problem ? (
              <Button
                testID={`${testID}-retry-${index + 1}`}
                variant="outline"
                label={t('common.tryAgain')}
                disabled={disabled}
                onPress={() => {
                  onChange?.();
                  void photos.retry(item.key);
                }}
              />
            ) : null}
            <Button
              testID={`${testID}-remove-${index + 1}`}
              variant="outline"
              label={t('files.remove', { name })}
              disabled={disabled}
              onPress={() => {
                onChange?.();
                photos.remove(item.key);
              }}
            />
          </View>
        );
      })}
      {photos.busy ? <Text style={styles.muted}>{t('files.wait')}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  all: { gap: 12 },
  muted: { color: colors.muted, fontSize: 14 },
  item: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 8 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  picture: { width: 64, height: 64, borderRadius: 8 },
  noPicture: { backgroundColor: colors.soft },
  words: { flex: 1, gap: 4 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  error: { color: colors.danger, fontSize: 14 },
  strong: { fontWeight: '600' },
});
