'use client';

import type { DownloadedFile } from '@hsp/shared/api';
import { isPicture, type FileKindName } from '@hsp/shared/format';
import { useMutation } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { saveDownload } from '@/lib/saveDownload';
import { AuthImage } from './AuthImage';

/** One file of a record (an `li`): a picture is shown on the page; a PDF is only downloaded, never shown inside HSP (F-007 AC-2.6, F-008 AC-9.1). */
export function StoredFile({
  ownerId,
  file,
  number,
  name: ownName,
  alt,
  notShownText,
  load,
  children,
}: {
  /** The record of the file, for the query cache. */
  ownerId: string;
  file: { id: string; kind: FileKindName };
  /** Its place in the list, from 1. */
  number: number;
  /** Its name on the page and for a screen reader; "Picture n" or "PDF n" when not given. */
  name?: string;
  /** What a screen reader says for the picture, when "Picture n" is not enough. */
  alt?: string;
  /** See `AuthImage`. */
  notShownText?: string;
  load: () => Promise<DownloadedFile>;
  /** More about this file: a warning, more buttons. */
  children?: ReactNode;
}) {
  const { t } = useTranslation();
  const download = useMutation({ mutationFn: load, onSuccess: saveDownload });
  const name = ownName ?? t(isPicture(file.kind) ? 'files.picture' : 'files.pdf', { number });
  return (
    <li className="flex flex-col items-start gap-2" data-testid={`file-${number}`}>
      <p className="font-medium">{name}</p>
      {isPicture(file.kind) && (
        <AuthImage
          fileKey={[ownerId, file.id]}
          kind={file.kind}
          alt={alt ?? name}
          load={load}
          notShownText={notShownText}
        />
      )}
      <Button
        variant="outline"
        size="sm"
        disabled={download.isPending}
        aria-label={t('files.downloadNamed', { name })}
        onClick={() => download.mutate()}
      >
        {t('files.download')}
      </Button>
      {download.isError && <FormAlert>{notShownText ?? t('files.notShown')}</FormAlert>}
      {children}
    </li>
  );
}
