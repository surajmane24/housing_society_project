import { complaintPhotoProblem, discardComplaintPhoto, uploadComplaintPhoto } from '@hsp/shared/api';
import type { FileLimits } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { PhotoUploadList } from '@/components/files/PhotoUploadList';
import { usePhotoUploads } from '@/components/files/usePhotoUploads';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** The photos of a form about a complaint. The form asks `confirmSave()` before it sends: a photo that failed is never left out silently (AC-3.9). */
export function useComplaintPhotos(limits: FileLimits) {
  const client = useHspClient();
  const uploads = usePhotoUploads({
    limits,
    upload: (file) => uploadComplaintPhoto(client, file),
    discard: (id) => discardComplaintPhoto(client, id),
  });
  return { ...uploads, limits };
}

/** "Add photo" with the photos, and the line of AC-15.6. */
export function PhotoUpload({
  testID = 'photos',
  photos,
  error,
  disabled,
  onChange,
}: {
  testID?: string;
  photos: ReturnType<typeof useComplaintPhotos>;
  error?: string | undefined;
  disabled: boolean;
  onChange?: () => void;
}) {
  const { t } = useTranslation();
  const { limits } = photos;
  return (
    <>
      <PhotoUploadList
        testID={testID}
        hint={t('complaints.photo.hint', { max: limits.maxFiles, size: limits.maxBytes / 1024 / 1024 })}
        limits={limits}
        photos={photos}
        problemText={(problem) => complaintPhotoProblem(problem, t)}
        error={error}
        disabled={disabled}
        {...(onChange ? { onChange } : {})}
      />
      <Text style={styles.privacy} testID={`${testID}-privacy`}>
        {t('complaints.photo.privacy')}
      </Text>
    </>
  );
}

const styles = StyleSheet.create({ privacy: { color: colors.text, fontSize: 14, fontWeight: '500' } });
