'use client';

import {
  describeError,
  useStatementRows,
  type StatementLayout,
  type StatementRawRow,
  type StatementReadLine,
} from '@hsp/shared/api';
import {
  AMOUNT_FORMS,
  HEADING_ROW_MAX,
  layoutProblems,
  statementFields,
  withAmountForm,
  type AmountForm,
  type StatementField,
} from '@hsp/shared/validation';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { SampleLines } from './SampleLines';

/** What a person looks at while choosing: the columns so far, and the heading row with the rows below it as they stand in the file. */
export interface ColumnChoice {
  layout: StatementLayout;
  headings: string[];
  rows: StatementRawRow[];
  /** How the server read these rows already, and with which columns. */
  known?: { layout: StatementLayout; lines: StatementReadLine[] };
}

/** The letter of a column as a spreadsheet names it: 0 is A, 26 is AA. */
export const columnLetter = (column: number): string =>
  column < 26
    ? String.fromCharCode(65 + column)
    : columnLetter(Math.floor(column / 26) - 1) + columnLetter(column % 26);

/**
 * Step 2 of S-64: which column is which (AC-2.3, AC-2.4). Every change reads the first rows again on the server, without the file. The reading itself is
 * the server's: nothing here knows what a date or an amount looks like.
 */
export function ColumnsEditor({
  fileHash,
  choice,
  busy,
  onChange,
  onUse,
  onReadRow,
  onOtherRow,
}: {
  fileHash: string;
  choice: ColumnChoice;
  busy: boolean;
  onChange: (layout: StatementLayout) => void;
  onUse: () => void;
  /** Reads the file again with another heading row. */
  onReadRow: (headingRow: number) => void;
  /** Back to the list of the first rows, when the person chose the row there. */
  onOtherRow?: (() => void) | undefined;
}) {
  const { t } = useTranslation();
  const { layout, headings, rows, known } = choice;
  const [tried, setTried] = useState(false);
  const [headingRow, setHeadingRow] = useState(String(layout.headingRow));
  const first = useRef<HTMLSelectElement>(null);
  useEffect(() => first.current?.focus(), []);

  const problems = layoutProblems(layout);
  const complete = Object.keys(problems).length === 0;
  const isKnown = known !== undefined && JSON.stringify(known.layout) === JSON.stringify(layout);
  const sample = useStatementRows(useHspClient(), fileHash, layout, rows, complete && !isKnown && rows.length > 0);
  const count = Math.max(headings.length, ...rows.map((r) => r.cells.length));
  const row = /^\d{1,2}$/.test(headingRow.trim()) ? Number(headingRow) : 0;
  const rowFits = row >= 1 && row <= HEADING_ROW_MAX;

  const choose = (field: StatementField, value: string) => {
    const columns = { ...layout.columns };
    if (value === '') delete columns[field];
    else columns[field] = Number(value);
    onChange({ ...layout, columns });
  };
  // a column that is missing is said after the person tried to go on; one that is chosen twice at once
  const problemText = (field: StatementField) => {
    const key = problems[field];
    return key && (tried || key !== 'validation.required') ? t(key) : undefined;
  };

  return (
    <div className="space-y-4">
      <p className="text-sm">{t('statements.upload.checkColumns')}</p>
      {onOtherRow ? (
        <div className="flex flex-wrap items-center gap-3 text-sm">
          <span>
            {t('statements.upload.headingRow')}: <strong>{layout.headingRow}</strong>
          </span>
          <Button size="sm" variant="outline" disabled={busy} onClick={onOtherRow}>
            {t('statements.upload.otherRow')}
          </Button>
        </div>
      ) : (
        <form
          noValidate
          className="flex flex-wrap items-start gap-3"
          onSubmit={(e) => {
            e.preventDefault();
            if (rowFits) onReadRow(row);
          }}
        >
          <TextField
            id="headingRow"
            label={t('statements.upload.headingRow')}
            hint={t('statements.upload.headingRowHint')}
            inputMode="numeric"
            autoComplete="off"
            maxLength={2}
            value={headingRow}
            error={rowFits ? undefined : t('statements.upload.headingRowHint')}
            onChange={(e) => setHeadingRow(e.target.value)}
          />
          <Button
            type="submit"
            variant="outline"
            className="sm:mt-5"
            disabled={busy || !rowFits || row === layout.headingRow}
          >
            {t('statements.upload.readRow')}
          </Button>
        </form>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2">
          <FormField id="amountForm" label={t('statements.upload.amountForm')}>
            {(props) => (
              <NativeSelect
                {...props}
                ref={first}
                value={layout.amountForm}
                disabled={busy}
                onChange={(e) => onChange(withAmountForm(layout, e.target.value as AmountForm))}
              >
                {AMOUNT_FORMS.map((form) => (
                  <option key={form} value={form}>
                    {t(`statements.upload.form.${form}`)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
        </div>
        {statementFields(layout.amountForm).map(({ field, required }) => (
          <FormField
            key={field}
            id={`column-${field}`}
            label={t(`statements.columns.${field}`)}
            error={problemText(field)}
          >
            {(props) => (
              <NativeSelect
                {...props}
                value={layout.columns[field] ?? ''}
                disabled={busy}
                required={required}
                onChange={(e) => choose(field, e.target.value)}
              >
                <option value="">{t(required ? 'statements.upload.pickColumn' : 'statements.upload.noColumn')}</option>
                {Array.from({ length: count }, (_, i) => (
                  <option key={i} value={i}>
                    {headings[i]
                      ? t('statements.upload.columnOption', { letter: columnLetter(i), heading: headings[i] })
                      : columnLetter(i)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
        ))}
      </div>
      <section aria-label={t('statements.upload.sample')} className="space-y-2">
        <h3 className="font-medium">{t('statements.upload.sample')}</h3>
        {rows.length === 0 ? (
          <p className="text-muted-foreground text-sm">{t('statements.upload.noSample')}</p>
        ) : !complete ? (
          <p role="status" className="text-muted-foreground text-sm">
            {t('statements.upload.fixColumns')}
          </p>
        ) : isKnown ? (
          <SampleLines lines={known.lines} busy={false} />
        ) : sample.isError ? (
          <div className="flex flex-col items-start gap-3">
            <FormAlert>{describeError(sample.error, t)}</FormAlert>
            <Button size="sm" variant="outline" onClick={() => void sample.refetch()}>
              {t('common.tryAgain')}
            </Button>
          </div>
        ) : sample.data ? (
          <SampleLines
            // the server numbers the rows it got from 1; the person wants the number in the file
            lines={sample.data.map((l, i) => ({ ...l, rowNumber: rows[i]?.rowNumber ?? l.rowNumber }))}
            busy={sample.isFetching}
          />
        ) : (
          <p role="status" className="text-muted-foreground text-sm">
            {t('common.loading')}
          </p>
        )}
      </section>
      <Button
        disabled={busy}
        onClick={() => {
          setTried(true);
          if (complete) onUse();
        }}
      >
        {t('statements.upload.useColumns')}
      </Button>
    </div>
  );
}
