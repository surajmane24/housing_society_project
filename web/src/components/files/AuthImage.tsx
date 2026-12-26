'use client';

import { useFilePicture, type DownloadedFile } from '@hsp/shared/api';
import type { PictureKind } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';

/**
 * A stored picture, fetched with the login of the person and shown from a `data:` address (F-007 D-1): no address that works without a login, no
 * storage host, no change of the content security policy. When it cannot be loaded the place says so and the rest of the page stays (AC-2.12).
 */
export function AuthImage({
  fileKey,
  kind,
  load,
  alt,
  notShownText,
}: {
  /** Names the file in the query cache, e.g. the ids of the record and the file. */
  fileKey: readonly string[];
  kind: PictureKind;
  load: () => Promise<DownloadedFile>;
  alt: string;
  /** What stands in the place of a picture that cannot be loaded; "This file …" when not given. */
  notShownText?: string | undefined;
}) {
  const { t } = useTranslation();
  const picture = useFilePicture(fileKey, kind, load);
  if (picture.isPending)
    return (
      <p role="status" className="text-muted-foreground text-sm">
        {t('files.loading')}
      </p>
    );
  if (!picture.data)
    return (
      <p role="alert" className="text-destructive text-sm">
        {notShownText ?? t('files.notShown')}
      </p>
    );
  return <img src={picture.data} alt={alt} className="h-auto max-w-full rounded-md border" />;
}
