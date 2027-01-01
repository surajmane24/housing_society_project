'use client';

import {
  describeError,
  fieldErrorTexts,
  isLineChanged,
  SET_ASIDE_REASONS,
  type LineAction,
  type SetAsideInput,
  type StatementLine,
} from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import {
  checkParts,
  lineReceivedFromSchema,
  lineReferenceSchema,
  reasonSchema,
  restToPlace,
  SPLIT_MAX,
} from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatPicker, type PickedFlat } from '@/components/form/FlatPicker';
import { FormDialog } from '@/components/form/FormDialog';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { isDivided, onlyFlat, plannedParts, type LineDialogKind } from './lineParts';

interface DialogProps {
  line: StatementLine;
  busy: boolean;
  failure: unknown;
  onSend: (action: LineAction) => void;
  onClose: () => void;
}

/** The dialogs about one line. The version that is sent is the one the person saw when he opened it (AC-6.8). */
export function LineDialog({ kind, ...props }: { kind: LineDialogKind } & DialogProps) {
  switch (kind) {
    case 'flat':
      return <FlatDialog {...props} />;
    case 'split':
      return <SplitDialog {...props} />;
    case 'reference':
      return <ReferenceDialog {...props} />;
    case 'name':
      return <NameDialog {...props} />;
    case 'aside':
      return <AsideDialog {...props} />;
  }
}

function useRefusal({ failure, busy, onClose }: DialogProps) {
  const { t } = useTranslation();
  const fields = fieldErrorTexts(failure, t);
  return {
    fields,
    /** The frame of every dialog: open until it worked; after "changed by someone else" the person closes it and looks at the line again. */
    frame: {
      busy,
      blocked: isLineChanged(failure),
      failure: failure ? [describeError(failure, t), ...Object.values(fields)].join(' ') : undefined,
      onClose,
    },
  };
}
/** Which line this is about, in a dialog that covers it. */
const lineText = (line: StatementLine) => `${formatDateOnly(line.date)}, ${formatInr(line.openAmount)}`;

/** AC-6.2. */
function FlatDialog(props: DialogProps) {
  const { line, onSend } = props;
  const { t } = useTranslation();
  const { frame } = useRefusal(props);
  const now = onlyFlat(line);
  const [flats, setFlats] = useState<PickedFlat[]>(now?.label ? [{ flatId: now.id, label: now.label }] : []);
  const [missing, setMissing] = useState(false);
  return (
    <FormDialog
      {...frame}
      title={t('statements.dialog.flatTitle')}
      text={lineText(line)}
      confirmLabel={t('statements.dialog.flatConfirm')}
      failure={frame.failure ?? (missing && flats.length === 0 ? t('validation.flatsRequired') : undefined)}
      onConfirm={() => {
        const flat = flats[0];
        setMissing(!flat);
        if (flat)
          onSend({
            kind: 'flats',
            version: line.version,
            parts: [{ flatId: flat.flatId, amount: line.openAmount }],
          });
      }}
    >
      <FlatPicker single value={flats} onChange={setFlats} />
    </FormDialog>
  );
}

/** AC-6.3: 2 to 10 flats, and the amounts are exactly what is open. */
function SplitDialog(props: DialogProps) {
  const { line, onSend } = props;
  const { t } = useTranslation();
  const { frame } = useRefusal(props);
  const before = plannedParts(line).flatMap((p) => (p.flat.label ? [{ ...p.flat, label: p.flat.label, ...p }] : []));
  const [flats, setFlats] = useState<PickedFlat[]>(
    isDivided(line) ? before.map((p) => ({ flatId: p.flat.id, label: p.label })) : [],
  );
  const [amounts, setAmounts] = useState<Record<string, string>>(
    isDivided(line) ? Object.fromEntries(before.map((p) => [p.flat.id, p.amount])) : {},
  );
  const [tried, setTried] = useState(false);
  const rows = flats.map((f) => ({ flatId: f.flatId, amount: amounts[f.flatId] ?? '' }));
  const check = checkParts(line.openAmount, rows);
  const rest = restToPlace(
    line.openAmount,
    rows.map((r) => r.amount),
  );
  const problem =
    flats.length < 2
      ? t('statements.dialog.tooFewFlats')
      : flats.length > SPLIT_MAX
        ? t('statements.dialog.tooManyFlats')
        : check.sum && t(check.sum, { open: formatInr(line.openAmount) });
  return (
    <FormDialog
      {...frame}
      title={t('statements.dialog.splitTitle')}
      text={t('statements.dialog.splitText', { amount: formatInr(line.openAmount) })}
      confirmLabel={t('statements.dialog.splitConfirm')}
      failure={frame.failure ?? (tried && problem ? problem : undefined)}
      onConfirm={() => {
        setTried(true);
        if (!problem && check.parts) onSend({ kind: 'flats', version: line.version, parts: check.parts });
      }}
    >
      <FlatPicker value={flats} onChange={setFlats} />
      {flats.map((f, i) => (
        <TextField
          key={f.flatId}
          id={`part-${f.flatId}`}
          label={t('statements.dialog.amountFor', { flat: f.label })}
          inputMode="decimal"
          autoComplete="off"
          value={amounts[f.flatId] ?? ''}
          error={tried && check.rows[i]?.amount ? t(check.rows[i].amount) : undefined}
          onChange={(e) => setAmounts({ ...amounts, [f.flatId]: e.target.value })}
        />
      ))}
      {flats.length > 0 && rest !== null && (
        <p role="status" className="text-sm font-medium" data-testid="rest-to-place">
          {rest.startsWith('-')
            ? t('statements.dialog.tooMuch', { amount: formatInr(rest.slice(1)) })
            : t('statements.dialog.rest', { amount: formatInr(rest) })}
        </p>
      )}
    </FormDialog>
  );
}

/** AC-6.4. */
function ReferenceDialog(props: DialogProps) {
  const { line, onSend } = props;
  const { t } = useTranslation();
  const { fields, frame } = useRefusal(props);
  const [typed, setTyped] = useState(line.referenceTyped ?? '');
  const [error, setError] = useState<string>();
  return (
    <FormDialog
      {...frame}
      title={t('statements.dialog.referenceTitle')}
      text={`${lineText(line)}. ${t('statements.dialog.referenceText')}`}
      confirmLabel={t('common.save')}
      onConfirm={() => {
        const parsed = lineReferenceSchema.safeParse(typed);
        // an empty field takes back what was typed; when nothing was, something is missing
        const missing = parsed.success && parsed.data === '' && !line.reference && !line.referenceTyped;
        setError(parsed.success ? (missing ? t('validation.required') : undefined) : t('validation.reference'));
        if (parsed.success && !missing)
          onSend({ kind: 'change', input: { version: line.version, reference: parsed.data } });
      }}
    >
      <TextField
        id="line-reference"
        label={t('statements.columns.reference')}
        hint={line.reference ? t('statements.dialog.referenceRead', { reference: line.reference }) : undefined}
        autoComplete="off"
        value={typed}
        error={error ?? fields.reference}
        onChange={(e) => setTyped(e.target.value)}
      />
    </FormDialog>
  );
}

/** "Received from" (D-11). On a divided line the name stands on every receipt, and that is said before anything is typed (14.2, Q28). */
function NameDialog(props: DialogProps) {
  const { line, onSend } = props;
  const { t } = useTranslation();
  const { fields, frame } = useRefusal(props);
  const divided = isDivided(line);
  const byPerson = Boolean(line.receivedFromSource) && line.receivedFromSource !== 'OWNER';
  const [typed, setTyped] = useState(byPerson ? (line.receivedFrom ?? '') : '');
  const [error, setError] = useState<string>();
  return (
    <FormDialog
      {...frame}
      title={t('statements.receivedFrom.label')}
      text={`${lineText(line)}. ${t(divided ? 'statements.dialog.nameTextSplit' : 'statements.dialog.nameText')}`}
      confirmLabel={t('common.save')}
      onConfirm={() => {
        const parsed = lineReceivedFromSchema.safeParse(typed);
        setError(parsed.success ? undefined : t(parsed.error.issues[0]?.message ?? 'validation.text'));
        if (parsed.success) onSend({ kind: 'change', input: { version: line.version, receivedFrom: parsed.data } });
      }}
    >
      <TextField
        id="line-name"
        label={t('statements.receivedFrom.label')}
        hint={divided ? t('statements.receivedFrom.splitTyped') : undefined}
        autoComplete="off"
        value={typed}
        error={error ?? fields.receivedFrom}
        onChange={(e) => setTyped(e.target.value)}
      />
      {line.payerName && (
        <Button
          size="sm"
          variant="outline"
          className="h-auto min-h-9 justify-self-start py-1 text-left [overflow-wrap:anywhere] whitespace-normal"
          onClick={() => setTyped(line.payerName ?? '')}
        >
          {t('statements.dialog.takeBankName', { name: line.payerName })}
        </Button>
      )}
    </FormDialog>
  );
}

/** AC-6.6. */
function AsideDialog(props: DialogProps) {
  const { line, onSend } = props;
  const { t } = useTranslation();
  const { fields, frame } = useRefusal(props);
  const [reason, setReason] = useState<SetAsideInput['reason'] | ''>('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; note?: string }>({});
  return (
    <FormDialog
      {...frame}
      title={t('statements.dialog.asideTitle')}
      text={`${lineText(line)}. ${t('statements.dialog.asideText')}`}
      confirmLabel={t('statements.line.setAside')}
      onConfirm={() => {
        if (reason === '') return setErrors({ reason: t('validation.required') });
        if (reason !== 'OTHER') return onSend({ kind: 'set-aside', input: { version: line.version, reason } });
        const parsed = reasonSchema.safeParse({ reason: note });
        setErrors(parsed.success ? {} : { note: t(parsed.error.issues[0]?.message ?? 'validation.text') });
        if (parsed.success)
          onSend({ kind: 'set-aside', input: { version: line.version, reason, note: parsed.data.reason } });
      }}
    >
      <FormField id="aside-reason" label={t('statements.dialog.reason')} error={errors.reason}>
        {(p) => (
          <NativeSelect
            {...p}
            value={reason}
            onChange={(e) => {
              setReason(e.target.value as typeof reason);
              setErrors({});
            }}
          >
            <option value="">{t('statements.dialog.chooseReason')}</option>
            {SET_ASIDE_REASONS.map((r) => (
              <option key={r} value={r}>
                {t(`statements.setAside.${r}`)}
              </option>
            ))}
          </NativeSelect>
        )}
      </FormField>
      {reason === 'OTHER' && (
        <TextField
          id="aside-note"
          label={t('statements.dialog.note')}
          autoComplete="off"
          value={note}
          error={errors.note ?? fields.note}
          onChange={(e) => setNote(e.target.value)}
        />
      )}
    </FormDialog>
  );
}
