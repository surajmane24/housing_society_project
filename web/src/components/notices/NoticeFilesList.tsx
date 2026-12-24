'use client';

import {
  describeNoticeError,
  downloadNoticeFile,
  useRemoveNoticeFile,
  type NoticeDetails,
  type NoticeFile,
} from '@hsp/shared/api';
import { isPicture } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { StoredFile } from '@/components/files/StoredFile';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** The files of a notice (AC-9.1, 9.6); for a manager with "Remove file", also on a withdrawn notice (AC-3.7). Nothing for a notice without files. */
export function NoticeFilesList({ notice }: { notice: NoticeDetails }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const remove = useRemoveNoticeFile(client, notice.id);
  /** The version behind the open question: a file is never taken from a newer notice that nobody has seen. */
  const [seen, setSeen] = useState(0);
  // the last file may be gone while the reason of a refusal still has to be read
  if (notice.files.length === 0 && !remove.isError) return null;

  const question = (file: NoticeFile, name: string) => (
    <ConfirmDialog
      trigger={
        <Button
          variant="outline"
          size="sm"
          disabled={remove.isPending}
          aria-label={`${t('notices.files.remove')}: ${name}`}
        >
          {t('notices.files.remove')}
        </Button>
      }
      onOpenChange={(open) => {
        if (!open) return;
        remove.reset();
        setSeen(notice.manage?.version ?? 0);
      }}
      title={t('notices.files.removeTitle', { name })}
      description={t('notices.files.removeText')}
      confirmLabel={t('notices.files.remove')}
      cancelLabel={t('notices.action.goBack')}
      onConfirm={() => remove.mutate({ fileId: file.id, version: seen })}
    />
  );

  return (
    <Card data-testid="notice-files">
      <CardContent className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('notices.fields.files')}</h2>
        {remove.isError && <FormAlert>{describeNoticeError(remove.error, t)}</FormAlert>}
        <ul className="flex flex-col gap-6">
          {notice.files.map((file, index) => {
            const number = index + 1;
            const picture = isPicture(file.kind);
            return (
              <StoredFile
                key={file.id}
                ownerId={notice.id}
                file={file}
                number={number}
                alt={t('notices.files.alt', { number })}
                load={() => downloadNoticeFile(client, notice.id, file.id)}
              >
                {!picture && <p className="text-muted-foreground text-sm">{t('notices.files.pdfNote')}</p>}
                {notice.manage?.actions.removeFiles &&
                  question(file, t(picture ? 'files.picture' : 'files.pdf', { number }))}
              </StoredFile>
            );
          })}
        </ul>
      </CardContent>
    </Card>
  );
}
