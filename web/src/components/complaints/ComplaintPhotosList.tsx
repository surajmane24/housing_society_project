'use client';

import type { ComplaintPhoto, DownloadedFile } from '@hsp/shared/api';
import { photoGoneText } from '@hsp/shared/format';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StoredFile } from '@/components/files/StoredFile';

/** Where the photos of one view come from. The two views have their own calls and their own places in the cache (AC-5.11). */
export interface PhotoSource {
  /** Different for the raiser and for a handler, and for every complaint. */
  cacheKey: string;
  load: (photoId: string) => Promise<DownloadedFile>;
  /** "Remove" at a photo, or nothing. */
  removeButton: (photo: ComplaintPhoto & { id: string }, name: string) => ReactNode;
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
  if (photos.length === 0) return null;
  return (
    <ul className="grid gap-4 sm:grid-cols-2">
      {photos.map((photo) => {
        const { id, kind, place } = photo;
        const name = t(`complaints.photo.${of}`, { number: place }) as string;
        if (photo.state !== 'THERE' || !id || !kind)
          return (
            <li key={place} className="flex flex-col gap-1" data-testid="photo-gone">
              <p className="font-medium">{name}</p>
              <p className="text-muted-foreground text-sm">{photoGoneText(photo.state, t)}</p>
            </li>
          );
        return (
          <StoredFile
            key={place}
            ownerId={source.cacheKey}
            file={{ id, kind }}
            number={place}
            name={name}
            notShownText={t('complaints.photo.notShown')}
            load={() => source.load(id)}
          >
            {source.removeButton({ ...photo, id }, name)}
          </StoredFile>
        );
      })}
    </ul>
  );
}
