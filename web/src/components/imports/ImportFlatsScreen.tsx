'use client';

import {
  ApiError,
  describeError,
  importAddsAnything,
  importFileProblem,
  useImportErrorFile,
  useImportPreview,
  useImportTemplate,
  useRunImport,
  XLSX_TYPE,
  type ImportPreview,
  type ImportResult,
  type ImportRowMessage,
} from '@hsp/shared/api';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FileUpload } from '@/components/form/FileUpload';
import { FormAlert } from '@/components/form/FormAlert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { saveDownload } from '@/lib/saveDownload';

const COUNT_KEYS = [
  'newWings',
  'newFlats',
  'unchangedFlats',
  'newPeople',
  'linksToExistingPeople',
  'newLinks',
  'unchangedLinks',
  'existingPeopleAddressUnchanged',
] as const;
/** The server sends every finding of a small file and the first part of a large one; the error file has all of them. */
const SHOWN = 100;

/**
 * S-17 (US-11, web only): download the template, choose the file, see the check, download the file with the errors, import.
 * The file is checked as soon as it is chosen; the import button is on only when the check has no errors (AC-11.2 to 11.4).
 */
export function ImportFlatsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const template = useImportTemplate(client);
  const preview = useImportPreview(client);
  const errorFile = useImportErrorFile(client);
  const run = useRunImport(client);
  const [file, setFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | undefined>();
  const [checked, setChecked] = useState<ImportPreview | null>(null);
  const [result, setResult] = useState<ImportResult | null>(null);
  const [failure, setFailure] = useState<unknown>(null);

  const reset = () => {
    setFile(null);
    setChecked(null);
    setResult(null);
    setFailure(null);
    setFileError(undefined);
  };

  const choose = (chosen: File | null) => {
    setChecked(null);
    setResult(null);
    setFailure(null);
    if (!chosen) {
      setFile(null);
      return;
    }
    const problem = importFileProblem(chosen);
    if (problem) {
      setFile(null);
      setFileError(t(`import.${problem}`));
      return;
    }
    setFileError(undefined);
    setFile(chosen);
    preview.mutate(chosen, {
      onSuccess: setChecked,
      onError: (e) => {
        setFile(null); // B-022: the name of a refused file does not stay under "No file chosen"
        setFailure(e);
      },
    });
  };

  const startImport = () => {
    if (!file || !checked) return;
    setFailure(null);
    run.mutate(
      { file, fileHash: checked.fileHash },
      {
        onSuccess: setResult,
        onError: (e) => {
          // the server checked the file again and found errors: show them like a check
          const found = e instanceof ApiError && e.code === 'IMPORT_HAS_ERRORS' ? e.details.preview : undefined;
          if (found && typeof found === 'object') setChecked(found as ImportPreview);
          setFailure(e);
        },
      },
    );
  };

  const message = (m: ImportRowMessage) => t(m.messageKey, { ...m.params, defaultValue: m.messageKey });
  const busy = preview.isPending || run.isPending;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold">{t('import.title')}</h1>
        <p className="text-sm text-muted-foreground">{t('import.intro')}</p>
      </header>

      <Card>
        <CardContent className="space-y-3 pt-6">
          <h2 className="text-lg font-medium">{t('import.step1')}</h2>
          <p className="text-sm">{t('import.step1Text')}</p>
          <p className="text-sm">{t('import.emailRequired')}</p>
          <Button
            variant="outline"
            disabled={template.isPending}
            onClick={() => template.mutate(undefined, { onSuccess: saveDownload, onError: setFailure })}
          >
            {template.isPending ? t('import.downloading') : t('import.downloadTemplate')}
          </Button>
        </CardContent>
      </Card>

      <Card>
        <CardContent className="space-y-3 pt-6">
          <h2 className="text-lg font-medium">{t('import.step2')}</h2>
          <FileUpload
            label={t('import.chooseFile')}
            accept={`.xlsx,${XLSX_TYPE}`}
            file={file}
            error={fileError}
            disabled={busy || result !== null}
            chosenText={file ? t('import.chosen', { name: file.name }) : undefined}
            onSelect={choose}
          />
          {preview.isPending && (
            <p role="status" className="text-sm">
              {t('import.checking')}
            </p>
          )}
        </CardContent>
      </Card>

      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}

      {checked && !result && (
        <Card>
          <CardContent className="space-y-4 pt-6">
            <h2 className="text-lg font-medium">{t('import.step3')}</h2>
            <dl className="grid grid-cols-1 gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
              {COUNT_KEYS.map((key) => (
                <div key={key} className="flex justify-between gap-4 border-b py-1">
                  <dt>{t(`import.counts.${key}`)}</dt>
                  <dd className="font-medium">{checked.counts[key]}</dd>
                </div>
              ))}
            </dl>
            {checked.ignoredSheets.length > 0 && (
              <p className="text-sm text-muted-foreground">
                {t('import.ignoredSheets', { names: checked.ignoredSheets.join(', ') })}
              </p>
            )}
            {checked.errorCount === 0 ? (
              <FormAlert tone="info">{t('import.noErrors')}</FormAlert>
            ) : (
              <MessageTable
                title={t('import.errorsTitle', { count: checked.errorCount })}
                rows={checked.errors}
                total={checked.errorCount}
                text={message}
                tone="error"
              />
            )}
            {checked.warningCount > 0 && (
              <MessageTable
                title={t('import.warningsTitle', { count: checked.warningCount })}
                rows={checked.warnings}
                total={checked.warningCount}
                text={message}
                tone="warning"
              />
            )}
            {checked.errorCount > 0 && file && (
              <Button
                variant="outline"
                disabled={errorFile.isPending}
                onClick={() => errorFile.mutate(file, { onSuccess: saveDownload, onError: setFailure })}
              >
                {t('import.downloadErrors')}
              </Button>
            )}
          </CardContent>
        </Card>
      )}

      {checked && checked.errorCount === 0 && !result && (
        <Card>
          <CardContent className="space-y-3 pt-6">
            <h2 className="text-lg font-medium">{t('import.step4')}</h2>
            {!importAddsAnything(checked.counts) && <p className="text-sm">{t('import.nothingToAdd')}</p>}
            {run.isPending && (
              <p role="status" className="text-sm">
                {t('import.importing')}
              </p>
            )}
            <Button
              disabled={!checked.canImport || !importAddsAnything(checked.counts) || run.isPending}
              onClick={startImport}
            >
              {t('import.importNow')}
            </Button>
          </CardContent>
        </Card>
      )}

      {result && (
        <Card>
          <CardContent className="space-y-3 pt-6">
            <FormAlert tone="info">{t('import.done')}</FormAlert>
            <p className="text-sm">
              {t('import.doneCounts', {
                flats: result.counts.newFlats,
                people: result.counts.newPeople,
                links: result.counts.newLinks,
                seconds: Math.max(0.1, Math.round(result.durationMs / 100) / 10),
              })}
            </p>
            <div className="flex flex-wrap gap-3">
              <Link href="/flats" className={buttonVariants()}>
                {t('import.toFlats')}
              </Link>
              <Button variant="outline" onClick={reset}>
                {t('import.another')}
              </Button>
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  );
}

function MessageTable({
  title,
  rows,
  total,
  text,
  tone,
}: {
  title: string;
  rows: ImportRowMessage[];
  total: number;
  text: (m: ImportRowMessage) => string;
  tone: 'error' | 'warning';
}) {
  const { t } = useTranslation();
  const shown = rows.slice(0, SHOWN);
  return (
    <section aria-label={title} className="space-y-2">
      <h3 className={tone === 'error' ? 'font-medium text-destructive' : 'font-medium'}>{title}</h3>
      <div className="overflow-x-auto">
        <table className="w-full text-left text-sm">
          <thead>
            <tr className="border-b">
              <th className="py-1 pr-3">{t('import.columns.sheet')}</th>
              <th className="py-1 pr-3">{t('import.columns.row')}</th>
              <th className="py-1 pr-3">{t('import.columns.column')}</th>
              <th className="py-1">{t('import.columns.message')}</th>
            </tr>
          </thead>
          <tbody>
            {shown.map((m, i) => (
              <tr key={i} className="border-b align-top">
                <td className="py-1 pr-3">{m.sheet}</td>
                <td className="py-1 pr-3">{m.row}</td>
                <td className="py-1 pr-3">{m.column}</td>
                <td className="py-1">{text(m)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {total > shown.length && (
        <p className="text-sm text-muted-foreground">{t('import.onlyFirst', { shown: shown.length })}</p>
      )}
    </section>
  );
}
