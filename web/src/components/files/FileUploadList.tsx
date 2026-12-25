'use client';

import { fileProblemText } from '@hsp/shared/format';
import type { FileLimits } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { FileUpload } from '@/components/form/FileUpload';
import { Button } from '@/components/ui/button';
import type { UploadItem } from './useFileUploads';

const MEGABYTE = 1024 * 1024;

/** The chooser for several files with what was chosen: a small picture or a PDF mark, "Uploading…" or the reason of a refusal, and "Remove". */
export function FileUploadList({
  label,
  hint,
  error,
  accept,
  limits,
  items,
  saveRefused,
  problemText,
  disabled,
  onAdd,
  onRemove,
}: {
  label: string;
  hint?: string;
  error?: string | undefined;
  accept: string;
  limits: FileLimits;
  items: UploadItem[];
  /** `saveRefused` of `useFileUploads`: a save was tried although these files were not uploaded. */
  saveRefused: boolean;
  /** Other words of the feature for a problem; the usual ones where it gives none. */
  problemText?: (problem: unknown) => string | undefined;
  disabled?: boolean;
  onAdd: (files: File[]) => void;
  onRemove: (key: string) => void;
}) {
  const { t } = useTranslation();
  const texts = { maxFiles: limits.maxFiles, maxMegabytes: limits.maxBytes / MEGABYTE };
  let number = 0;
  return (
    <div className="flex flex-col gap-3">
      <FileUpload
        label={label}
        hint={hint}
        accept={accept}
        multiple
        error={error}
        disabled={Boolean(disabled)}
        onSelectMany={onAdd}
      />
      {items.length > 0 && (
        <ul className="flex flex-col gap-2" data-testid="upload-items">
          {items.map((item) => {
            // a refused file keeps the name of the device so the person knows which one it was; a good one only has a number
            if (!item.problem) number += 1;
            const name = item.problem
              ? (item.localName ?? '')
              : item.kind
                ? t(item.kind === 'PDF' ? 'files.pdf' : 'files.picture', { number })
                : t('files.file', { number });
            return (
              <li key={item.key} className="flex items-center gap-3 rounded-md border p-2 text-sm">
                {item.preview ? (
                  <img src={item.preview} alt="" className="size-14 shrink-0 rounded object-cover" />
                ) : (
                  <span
                    aria-hidden="true"
                    className="bg-secondary text-secondary-foreground flex size-14 shrink-0 items-center justify-center rounded text-xs font-medium"
                  >
                    {item.problem ? '!' : (item.kind ?? '…')}
                  </span>
                )}
                <div className="min-w-0 flex-1 [overflow-wrap:anywhere]">
                  <p>{name}</p>
                  {item.problem ? (
                    <>
                      <p role="alert" className="text-destructive">
                        {problemText?.(item.problem) ?? fileProblemText(item.problem, t, texts)}
                      </p>
                      {saveRefused && (
                        <p role="alert" className="text-destructive font-medium">
                          {t('files.notUploaded')}
                        </p>
                      )}
                    </>
                  ) : (
                    !item.id && (
                      <p role="status" className="text-muted-foreground flex items-center gap-2">
                        <span
                          aria-hidden="true"
                          className="size-3 animate-spin rounded-full border-2 border-current border-t-transparent"
                        />
                        {t('files.uploading')}
                      </p>
                    )
                  )}
                </div>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={Boolean(disabled)}
                  aria-label={t('files.remove', { name })}
                  onClick={() => onRemove(item.key)}
                >
                  <span aria-hidden="true">×</span>
                </Button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
