'use client';

import {
  ApiError,
  describeError,
  newRequestKey,
  statementFileProblem,
  usePreviewStatement,
  useBankAccounts,
  useSaveStatement,
  type BankAccount,
  type BankStatement,
  type StatementLayout,
  type StatementPreview,
  type StatementWarning,
} from '@hsp/shared/api';
import Link from 'next/link';
import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FileUpload } from '@/components/form/FileUpload';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { StepsCard } from '@/components/form/StepsCard';
import { TickField } from '@/components/form/TickField';
import { Loaded } from '@/components/list/Loaded';
import { BackToStatements } from '@/components/statements/BackToStatements';
import { Button, buttonVariants } from '@/components/ui/button';
import { ColumnsEditor, type ColumnChoice } from './ColumnsEditor';
import { HeadingRowChooser } from './HeadingRowChooser';
import { ReadFigures } from './ReadFigures';

const SAMPLE = 10;
const ACCEPT =
  '.xlsx,.csv,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,application/vnd.ms-excel';
/** These two are about the columns and stand beside them; the others stand with the figures. */
const COLUMN_WARNINGS: readonly StatementWarning['code'][] = [
  'LAYOUT_CHANGED',
  'REFERENCE_REPEATS',
  'OTHER_SHEETS_IGNORED',
];

/** The columns as the server read the file; null when it found no headings. */
const columnsOf = ({ layout, headings, sampleRows, sampleLines }: StatementPreview): ColumnChoice | null =>
  layout ? { layout, headings, rows: sampleRows, known: { layout, lines: sampleLines } } : null;

/** S-64: bank account and file, the columns (only when they are new or changed), the check, "Continue" (US-2 to US-4). No payment is recorded here. */
export function UploadStatementScreen() {
  const { t } = useTranslation();
  const accounts = useBankAccounts(useHspClient());
  const [saved, setSaved] = useState<BankStatement | null>(null);
  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <h1 className="text-2xl font-semibold">{t('statements.upload.title')}</h1>
          {!saved && <p className="text-muted-foreground text-sm">{t('statements.upload.nothingRecorded')}</p>}
        </div>
        <BackToStatements />
      </header>
      {saved ? (
        <div className="space-y-4">
          <FormAlert tone="info">{t('statements.upload.done')}</FormAlert>
          <Link href="/bank-statements" className={buttonVariants()}>
            {t('statements.upload.toList')}
          </Link>
        </div>
      ) : (
        <Loaded query={accounts} failedText={t('statements.accounts.loadFailed')}>
          {(all) => <UploadSteps accounts={all.filter((a) => a.active)} onSaved={setSaved} />}
        </Loaded>
      )}
    </div>
  );
}

function UploadSteps({ accounts, onSaved }: { accounts: BankAccount[]; onSaved: (statement: BankStatement) => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const read = usePreviewStatement(client);
  const save = useSaveStatement(client);
  const [chosenId, setChosenId] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | undefined>();
  const [preview, setPreview] = useState<StatementPreview | null>(null);
  /** The columns while a person chooses them; null: they are settled, or the heading row comes first. */
  const [choice, setChoice] = useState<ColumnChoice | null>(null);
  const [isSameAccount, setSameAccount] = useState(false);
  const [asksAccount, setAsksAccount] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  /** One key for one press; the same press again after a broken connection keeps it, so nothing is stored twice. Another look at the file is another press. */
  const key = useRef<string | null>(null);

  // AC-1.4: the only account that is in use is chosen already
  const account = accounts.find((a) => a.id === (accounts.length === 1 ? accounts[0]!.id : chosenId));
  const busy = read.isPending || save.isPending;
  const warnings = preview?.warnings ?? [];
  const has = (code: StatementWarning['code']) => warnings.some((w) => w.code === code);
  const otherAccount = has('ACCOUNT_DIGITS_DIFFER') || asksAccount;

  const look = (from: File, of: BankAccount, layout?: StatementLayout, stayOpen = false) => {
    setFailure(null);
    key.current = null;
    read.mutate(
      { file: from, bankAccountId: of.id, layout },
      {
        onSuccess: (found) => {
          setPreview(found);
          setSameAccount(false);
          setAsksAccount(false);
          setChoice(stayOpen || found.layoutSource === 'PROPOSED' ? columnsOf(found) : null);
        },
        onError: (e) => {
          setFailure(e);
          if (!layout) {
            // the name of a refused file does not stay under "No file chosen" (B-022)
            setFile(null);
            setPreview(null);
            setChoice(null);
          }
        },
      },
    );
  };
  const chooseAccount = (id: string) => {
    setChosenId(id);
    const of = accounts.find((a) => a.id === id);
    setPreview(null);
    setChoice(null);
    setFailure(null);
    // another account may remember other columns
    if (file && of) look(file, of);
  };
  const chooseFile = (chosen: File | null) => {
    setPreview(null);
    setChoice(null);
    setFailure(null);
    const problem = chosen && statementFileProblem(chosen);
    setFileError(problem ? t(`statements.upload.${problem}`) : undefined);
    setFile(problem ? null : chosen);
    if (chosen && !problem && account) look(chosen, account);
  };
  const settleColumns = () => {
    if (!file || !account || !choice || !preview) return;
    if (JSON.stringify(choice.layout) === JSON.stringify(preview.layout)) setChoice(null);
    else look(file, account, choice.layout);
  };
  const store = () => {
    if (!file || !account || !preview?.layout || !preview.fileHash) return;
    setFailure(null);
    key.current ??= newRequestKey();
    save.mutate(
      {
        key: key.current,
        input: {
          file,
          bankAccountId: account.id,
          layout: preview.layout,
          fileHash: preview.fileHash,
          accountDigitsConfirmed: isSameAccount,
        },
      },
      {
        onSuccess: onSaved,
        onError: (e) => {
          if (e instanceof ApiError && e.code === 'STATEMENT_ACCOUNT_DIGITS') setAsksAccount(true);
          setFailure(e);
        },
      },
    );
  };

  const warningText = (w: StatementWarning) =>
    w.code === 'ACCOUNT_DIGITS_DIFFER'
      ? null // it stands beside its tick
      : t(`statements.warning.${w.code}`, { row: w.rowNumber, count: w.count ?? 0 });
  const warningsOf = (besideColumns: boolean) =>
    warnings
      .filter((w) => COLUMN_WARNINGS.includes(w.code) === besideColumns && warningText(w))
      .map((w) => (
        <FormAlert key={w.code} tone="info">
          {warningText(w)}
        </FormAlert>
      ));

  if (accounts.length === 0)
    return (
      <div className="flex flex-col items-start gap-3">
        <p>{t('statements.upload.noAccount')}</p>
        <Link href="/bank-statements/accounts" className={buttonVariants()}>
          {t('statements.accounts.title')}
        </Link>
      </div>
    );

  const settled = preview?.layout && preview.counts && !choice;
  return (
    <>
      <StepsCard title={t('statements.upload.step1')}>
        <div className="max-w-md">
          <FormField id="account" label={t('statements.upload.account')}>
            {(props) => (
              <NativeSelect
                {...props}
                value={account?.id ?? ''}
                disabled={busy}
                onChange={(e) => chooseAccount(e.target.value)}
              >
                {accounts.length > 1 && <option value="">{t('statements.upload.chooseAccount')}</option>}
                {accounts.map((a) => (
                  <option key={a.id} value={a.id}>
                    {t('statements.accountName', { name: a.name, last4: a.last4 })}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
        </div>
        {!account && <p className="text-muted-foreground text-sm">{t('statements.upload.accountFirst')}</p>}
        <FileUpload
          label={t('statements.upload.file')}
          hint={t('statements.upload.fileHint')}
          accept={ACCEPT}
          file={file}
          error={fileError}
          disabled={busy || !account}
          chosenText={file ? t('statements.upload.chosen', { name: file.name }) : undefined}
          onSelect={chooseFile}
        />
        {read.isPending && (
          <p role="status" className="text-sm">
            {t('statements.upload.reading')}
          </p>
        )}
      </StepsCard>

      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}

      {preview && file && account && (
        <StepsCard title={t('statements.upload.step2')}>
          {warningsOf(true)}
          {choice ? (
            <ColumnsEditor
              key={`${preview.fileHash}-${choice.layout.headingRow}`}
              fileHash={preview.fileHash}
              choice={choice}
              busy={busy}
              onChange={(layout) => setChoice({ ...choice, layout })}
              onUse={settleColumns}
              onReadRow={(headingRow) =>
                look(file, account, { ...(preview.layout ?? choice.layout), headingRow }, true)
              }
              onOtherRow={preview.layoutSource === 'CHOOSE_ROW' ? () => setChoice(null) : undefined}
            />
          ) : preview.layoutSource === 'CHOOSE_ROW' ? (
            <HeadingRowChooser
              rows={preview.firstRows}
              onChoose={(row) =>
                setChoice({
                  layout: { headingRow: row.rowNumber, amountForm: 'TWO_COLUMNS', columns: {} },
                  headings: row.cells,
                  rows: preview.firstRows.filter((r) => r.rowNumber > row.rowNumber).slice(0, SAMPLE),
                })
              }
            />
          ) : (
            <div className="flex flex-wrap items-center gap-3 text-sm">
              <span>
                {t(
                  preview.layoutSource === 'REMEMBERED'
                    ? 'statements.upload.columnsRemembered'
                    : 'statements.upload.columnsGiven',
                )}
              </span>
              <Button size="sm" variant="outline" disabled={busy} onClick={() => setChoice(columnsOf(preview))}>
                {t('statements.upload.changeColumns')}
              </Button>
            </div>
          )}
        </StepsCard>
      )}

      {preview && account && (
        <StepsCard title={t('statements.upload.step3')}>
          {settled ? (
            <>
              <ReadFigures preview={preview} />
              {warningsOf(false)}
              {otherAccount && (
                <div className="border-destructive/40 space-y-2 rounded-md border px-3 py-2">
                  <p role="alert" className="text-destructive text-sm">
                    {t('statements.warning.ACCOUNT_DIGITS', { expected: account.last4 })}
                  </p>
                  <TickField
                    id="sameAccount"
                    label={t('statements.upload.sameAccount', { account: account.name })}
                    checked={isSameAccount}
                    disabled={busy}
                    onChange={setSameAccount}
                  />
                </div>
              )}
              <p className="text-muted-foreground text-sm">{t('statements.upload.continueHint')}</p>
              {save.isPending && (
                <p role="status" className="text-sm">
                  {t('statements.upload.saving')}
                </p>
              )}
              <Button disabled={busy || (otherAccount && !isSameAccount)} onClick={store}>
                {t('statements.upload.continue')}
              </Button>
            </>
          ) : (
            <p className="text-muted-foreground text-sm">{t('statements.upload.columnsFirst')}</p>
          )}
        </StepsCard>
      )}
    </>
  );
}
