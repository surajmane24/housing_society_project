'use client';

import { complaintPhotoProblem, discardComplaintPhoto, uploadComplaintPhoto } from '@hsp/shared/api';
import { acceptOf, type FileLimits } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FileUploadList } from '@/components/files/FileUploadList';
import { useFileUploads } from '@/components/files/useFileUploads';

/** The photos of a form about a complaint. The form asks `confirmSave()` before it sends: a photo that failed is never left out silently (AC-3.9, B-068). */
export function useComplaintPhotos(limits: FileLimits) {
  const client = useHspClient();
  const uploads = useFileUploads({
    limits,
    upload: (file) => uploadComplaintPhoto(client, file),
    discard: (id) => discardComplaintPhoto(client, id),
  });
  return { ...uploads, limits };
}

/** The chooser with the photos, and the line of AC-15.6. On a phone the browser offers the camera too (AC-3.4). */
export function PhotoUpload({
  photos,
  error,
  disabled,
  onChange,
}: {
  photos: ReturnType<typeof useComplaintPhotos>;
  error?: string | undefined;
  disabled: boolean;
  onChange?: () => void;
}) {
  const { t } = useTranslation();
  const { limits } = photos;
  return (
    <div className="flex flex-col gap-3">
      <FileUploadList
        label={t('complaints.photo.add')}
        hint={t('complaints.photo.hint', { max: limits.maxFiles, size: limits.maxBytes / 1024 / 1024 })}
        accept={acceptOf(limits)}
        limits={limits}
        items={photos.items}
        saveRefused={photos.saveRefused}
        problemText={(problem) => complaintPhotoProblem(problem, t)}
        error={error}
        disabled={disabled}
        onAdd={(files) => {
          onChange?.();
          photos.add(files);
        }}
        onRemove={(key) => {
          onChange?.();
          photos.remove(key);
        }}
      />
      <p className="text-sm font-medium" data-testid="photo-privacy">
        {t('complaints.photo.privacy')}
      </p>
      {photos.busy && (
        <p role="status" className="text-muted-foreground text-sm">
          {t('files.wait')}
        </p>
      )}
    </div>
  );
}
