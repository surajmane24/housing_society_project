import type { ComplaintPhoto, DownloadedFile } from '@hsp/shared/api';
import { photoGoneText } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { StoredFile } from '@/components/files/StoredFile';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { colors } from '@/theme';

/** Where the photos of one view come from. The two views have their own calls and their own places in the cache (AC-5.11). */
export interface PhotoSource {
  /** Different for the raiser and for a handler, and for every complaint. */
  cacheKey: string;
  load: (photoId: string) => Promise<DownloadedFile>;
  /** AC-11.3: takes back an own photo; absent on a closed complaint. The server checks both again. */
  takeBack?: ((photoId: string) => void) | undefined;
}

/** The photos of a complaint, a comment or a note. A photo that was taken away or deleted after 12 months keeps its place, with the reason as words. */
export function ComplaintPhotosList({
  photos,
  of,
  source,
}: {
  photos: ComplaintPhoto[];
  of: 'ofComplaint' | 'ofComment' | 'ofNote';
  source: PhotoSource;
}) {
  const { t } = useTranslation();
  const { takeBack } = source;
  return photos.map((photo) => {
    const { id, kind, place } = photo;
    const name = t(`complaints.photo.${of}`, { number: place }) as string;
    if (photo.state !== 'THERE' || !id || !kind)
      return (
        <View key={place} testID="photo-gone">
          <Text style={styles.name}>{name}</Text>
          <Text style={styles.muted}>{photoGoneText(photo.state, t)}</Text>
        </View>
      );
    return (
      <StoredFile
        key={place}
        ownerId={source.cacheKey}
        file={{ id, kind, width: photo.width, height: photo.height }}
        number={place}
        name={name}
        notShownText={t('complaints.photo.notShown')}
        load={() => source.load(id)}
      >
        {photo.mine && takeBack ? (
          <Button
            testID={`take-back-${id}`}
            variant="outline"
            label={t('complaints.photo.remove')}
            accessibilityLabel={`${t('complaints.photo.remove')}: ${name}`}
            onPress={() =>
              confirmAction({
                title: t('complaints.photo.removeTitle'),
                text: t('complaints.photo.removeText'),
                confirmLabel: t('complaints.photo.remove'),
                cancelLabel: t('complaints.photo.keep'),
                onConfirm: () => takeBack(id),
              })
            }
          />
        ) : null}
      </StoredFile>
    );
  });
}

const styles = StyleSheet.create({
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
