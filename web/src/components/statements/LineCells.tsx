'use client';

import { describeError, type LineAction, type StatementLine } from '@hsp/shared/api';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { PlainLine, PlainText, WholeDates } from '@/components/text/PlainText';
import { Badge } from '@/components/ui/badge';
import { Button, buttonVariants } from '@/components/ui/button';
import { handOverPayment } from '@/lib/paymentHandOver';
import {
  chequeForm,
  effectCountsOthers,
  isDivided,
  isOpen,
  onlyFlat,
  plannedParts,
  usedReference,
  type LineDialogKind,
} from './lineParts';

/** What a press in a line does: open a dialog about it, or send a change at once. */
export interface LineHandlers {
  ask: (line: StatementLine, dialog: LineDialogKind) => void;
  send: (line: StatementLine, action: LineAction) => void;
  /** The statement on the screen. */
  statementId: string;
  /** Nothing can be changed now: the lines are being recorded. */
  locked: boolean;
  /** Why the last press in this line was refused. */
  failureOf: (line: StatementLine) => unknown;
}
type CellProps = { line: StatementLine } & LineHandlers;

/** How a line is called in the name of a button: by its date and amount, never by a text of the bank. */
function useLineName() {
  const { t } = useTranslation();
  return (line: StatementLine) =>
    t('statements.line.name', { date: formatDateOnly(line.date), amount: formatInr(line.amount) });
}

/** The cells are stacked below each other on a phone, where the table writes small and grey; a line of a statement is read, not skimmed. */
const Cell = ({ children }: { children: ReactNode }) => (
  <div className="text-foreground flex min-w-0 flex-col items-start gap-1.5 text-sm">{children}</div>
);
const Small = ({ children }: { children: ReactNode }) => (
  <div className="text-muted-foreground text-xs">{children}</div>
);

function LineButton({
  line,
  locked,
  label,
  onPress,
}: {
  line: StatementLine;
  locked: boolean;
  label: string;
  onPress: () => void;
}) {
  const nameOf = useLineName();
  return (
    <Button
      size="sm"
      variant="outline"
      className="h-auto min-h-9 py-1 text-left whitespace-normal"
      disabled={locked}
      aria-label={`${label}: ${nameOf(line)}`}
      onClick={onPress}
    >
      {label}
    </Button>
  );
}

/** Date, the row of the file, and for a line that is ready the tick "is recorded with the next press" (AC-7.1). */
export function DateCell({ line, send, locked }: CellProps) {
  const { t } = useTranslation();
  const date = formatDateOnly(line.date);
  // whether a line is ready is said by the server alone; a person only says "not now"
  const canTick = line.state === 'MATCHED' && (line.ticked || line.hold);
  return (
    <div className="flex items-start gap-2">
      {canTick && (
        <input
          type="checkbox"
          className="mt-0.5 size-4 shrink-0"
          checked={line.ticked}
          disabled={locked}
          aria-label={t('statements.line.tick', { date, amount: formatInr(line.amount) })}
          onChange={() => send(line, { kind: 'change', input: { version: line.version, hold: !line.hold } })}
        />
      )}
      <div>
        <div className="whitespace-nowrap">{date}</div>
        <Small>{t('statements.upload.row', { row: line.rowNumber })}</Small>
      </div>
    </div>
  );
}

/** What the bank wrote: always plain text (AC-11.7). */
export function BankCell({ line, ask, locked }: CellProps) {
  const { t } = useTranslation();
  const reference = usedReference(line);
  const recordable = isOpen(line) && line.kind === 'TRANSFER';
  return (
    <Cell>
      {line.textsRemoved ? (
        <Small>{t('statements.textsRemoved')}</Small>
      ) : (
        <>
          {line.payerName && (
            <span className="font-medium">
              <PlainLine text={line.payerName} />
            </span>
          )}
          {line.bankText && <PlainText text={line.bankText} />}
        </>
      )}
      {reference && (
        <Small>
          {t('statements.columns.reference')}: <PlainLine text={reference} />
        </Small>
      )}
      {recordable && line.needs.includes('REFERENCE') && <p>{t('statements.needs.REFERENCE')}</p>}
      {recordable && (
        <LineButton
          line={line}
          locked={locked}
          label={t(reference ? 'statements.line.changeReference' : 'statements.line.typeReference')}
          onPress={() => ask(line, 'reference')}
        />
      )}
    </Cell>
  );
}

function ReceiptLink({ id, receipt }: { id: string; receipt: string | undefined }) {
  const { t } = useTranslation();
  return (
    <Link href={`/payments/${id}`} className="inline-block whitespace-nowrap underline underline-offset-4">
      {t('statements.line.receipt', { receipt: receipt ?? '' })}
    </Link>
  );
}

/** Why HSP thinks that the money is in the books already, or asks (US-4). */
function KnownHint({ line, send, locked, statementId }: CellProps) {
  const { t } = useTranslation();
  const known = line.known;
  if (!known) return null;
  const sure = line.state === 'ALREADY_RECORDED';
  const other = known.otherLine;
  const text = t(`statements.known.${sure ? 'SAME_REFERENCE' : known.why}`, {
    receipt: known.receiptNumber ?? '',
    date: formatDateOnly((known.why === 'REFERENCE_ON_OTHER_LINE' ? other?.date : known.receivedOn) ?? line.date),
    row: other?.rowNumber ?? '',
    amount: known.amount ? formatInr(known.amount) : '',
  });
  // another amount or a reversed receipt is not this money
  const canBeThis =
    isOpen(line) && Boolean(known.paymentId) && !['RECEIPT_REVERSED', 'REFERENCE_OTHER_AMOUNT'].includes(known.why);
  return (
    <div className="flex flex-col items-start gap-1.5">
      <p>
        <WholeDates text={text} />
        {known.flatLabel && ` (${known.flatLabel})`}
      </p>
      {known.paymentId && <ReceiptLink id={known.paymentId} receipt={known.receiptNumber} />}
      {other && other.statementId !== statementId && (
        <Link href={`/bank-statements/${other.statementId}`} className="underline underline-offset-4">
          {t('statements.line.otherStatement')}
        </Link>
      )}
      {canBeThis && (
        <LineButton
          line={line}
          locked={locked}
          label={t('statements.known.itIsThis')}
          onPress={() =>
            send(line, { kind: 'set-aside', input: { version: line.version, reason: 'ALREADY_RECORDED' } })
          }
        />
      )}
    </div>
  );
}

/** What is printed as "received from". A divided line never shows the owner of one flat as if he stood on every receipt (14.2). */
function ReceivedFrom({ line, ask, locked }: CellProps) {
  const { t } = useTranslation();
  const divided = isDivided(line);
  const typed = Boolean(line.receivedFromSource) && line.receivedFromSource !== 'OWNER';
  return (
    <>
      {divided && line.receivedFromSource === 'OWNER' && <Small>{t('statements.receivedFrom.splitOwners')}</Small>}
      {line.receivedFrom && (!divided || typed) && (
        <Small>
          {t('statements.receivedFrom.label')}: <PlainLine text={line.receivedFrom} />
        </Small>
      )}
      {divided && typed && <Small>{t('statements.receivedFrom.splitTyped')}</Small>}
      {line.needs.includes('RECEIVED_FROM') && <p>{t('statements.needs.RECEIVED_FROM')}</p>}
      <LineButton
        line={line}
        locked={locked}
        label={t(line.receivedFrom ? 'statements.line.changeName' : 'statements.line.typeName')}
        onPress={() => ask(line, 'name')}
      />
    </>
  );
}

/** State, flat with the reason, what the amount does to the dues, and everything that HSP asks about the line (AC-5.1 to AC-5.7). */
export function FlatCell(props: CellProps) {
  const { line, send, locked, failureOf } = props;
  const { t } = useTranslation();
  const flatName = (flat: { label?: string } | undefined) => flat?.label ?? t('statements.flatDeleted');
  const reasonText = (reasons: StatementLine['reasons']) =>
    reasons
      .map(({ sign, detail = '' }) =>
        // with several bill numbers it is not said which one counts
        t(`statements.sign.${sign === 'BILL_NUMBER' && !detail ? 'BILL_NUMBERS' : sign}`, {
          flat: detail,
          bill: detail,
          number: detail,
        }),
      )
      .join(' · ');
  const planned = plannedParts(line);
  const done = line.parts.filter((p) => p.status !== 'PLANNED');
  const flat = onlyFlat(line);
  const open = isOpen(line);
  const failure = failureOf(line);
  return (
    <Cell>
      <Badge variant={line.state === 'DATE_NOT_ALLOWED' ? 'destructive' : 'secondary'}>
        {t(`statements.state.${line.state}`)}
      </Badge>
      {open && planned.length > 1 && (
        <ul>
          {planned.map((p) => (
            <li key={p.flat.id}>
              <strong>{flatName(p.flat)}</strong> <span className="whitespace-nowrap">{formatInr(p.amount)}</span>
            </li>
          ))}
        </ul>
      )}
      {open && flat && <strong>{flatName(flat)}</strong>}
      {open && line.chosenByName ? (
        <Small>{t('statements.chosenBy', { name: line.chosenByName })}</Small>
      ) : (
        open && flat && planned.length === 0 && line.reasons.length > 0 && <p>{reasonText(line.reasons)}</p>
      )}
      {open && line.effect && (
        <p>
          {line.effect.duesNow && `${t('statements.line.duesNow', { amount: formatInr(line.effect.duesNow) })}: `}
          {t(`statements.effect.${line.effect.kind}`, { amount: formatInr(line.effect.amount ?? '0') })}
          {effectCountsOthers(line) && `. ${t('statements.line.othersCounted')}`}
        </p>
      )}
      {done.map((p) => (
        <div key={p.paymentId ?? `${p.flat.id}-${p.amount}`}>
          <strong>{flatName(p.flat)}</strong> <span className="whitespace-nowrap">{formatInr(p.amount)}</span>{' '}
          {p.paymentId && <ReceiptLink id={p.paymentId} receipt={p.receiptNumber} />}{' '}
          {p.status !== 'RECORDED' && <Badge variant="destructive">{t('statements.line.reversed')}</Badge>}
        </div>
      ))}
      {open && line.openAmount !== line.amount && (
        <p>{t('statements.line.openAmount', { amount: formatInr(line.openAmount) })}</p>
      )}
      <KnownHint {...props} />
      {open && planned.length === 0 && line.suggestions.length > 0 && (
        <ul className="flex flex-col gap-2">
          {line.suggestions.map((s) => (
            <li key={s.flat.id} className="flex flex-col items-start gap-1">
              <LineButton
                line={line}
                locked={locked}
                label={t('statements.line.take', { flat: flatName(s.flat) })}
                onPress={() =>
                  send(line, {
                    kind: 'flats',
                    version: line.version,
                    parts: [{ flatId: s.flat.id, amount: line.openAmount }],
                  })
                }
              />
              <Small>{reasonText(s.reasons)}</Small>
            </li>
          ))}
        </ul>
      )}
      {open && line.kind === 'TRANSFER' && (flat || planned.length > 1) && <ReceivedFrom {...props} />}
      {open && line.kind === 'CHEQUE' && (
        <p>{t(flat?.label ? 'statements.line.chequeForm' : 'statements.line.cheque')}</p>
      )}
      {open && line.kind === 'CASH' && <p>{t('statements.line.cash')}</p>}
      {line.setAside && (
        <div>
          <p>
            {t(`statements.setAside.${line.setAside.reason}`)}
            {line.setAside.note && (
              <>
                : <PlainLine text={line.setAside.note} />
              </>
            )}
          </p>
          <Small>
            {line.setAside.byName && `${line.setAside.byName}, `}
            {formatDateTime(line.setAside.at)}
          </Small>
        </div>
      )}
      {open && line.lastFailure && (
        <p className="text-destructive">{t(`statements.failure.${line.lastFailure}`, { defaultValue: '' })}</p>
      )}
      {Boolean(failure) && (
        <p role="alert" className="text-destructive">
          {describeError(failure, t)}
        </p>
      )}
    </Cell>
  );
}

/** What can be done with the line, by its state. The server decides again. */
export function ActionsCell({ line, ask, send, locked }: CellProps) {
  const { t } = useTranslation();
  const nameOf = useLineName();
  const flat = onlyFlat(line);
  const planned = plannedParts(line);
  if (line.state === 'SET_ASIDE')
    return (
      <div className="text-foreground">
        <LineButton
          line={line}
          locked={locked}
          label={t('statements.line.bringBack')}
          onPress={() => send(line, { kind: 'bring-back', version: line.version })}
        />
      </div>
    );
  if (!isOpen(line) && line.state !== 'DATE_NOT_ALLOWED') return null;
  return (
    <div className="text-foreground flex flex-wrap gap-2 sm:min-w-28 sm:flex-col sm:items-start">
      {isOpen(line) && (
        <>
          {line.kind === 'CHEQUE' && flat?.label && (
            <Link
              href={`/dues/${flat.id}/pay`}
              onClick={(e) => {
                // opened in another tab the form is empty (Q31); then nothing may wait in this one
                if (!(e.ctrlKey || e.metaKey || e.shiftKey || e.altKey)) handOverPayment(flat.id, chequeForm(line));
              }}
              aria-label={`${t('statements.line.recordCheque')}: ${nameOf(line)}`}
              className={buttonVariants({ size: 'sm' })}
            >
              {t('statements.line.recordCheque')}
            </Link>
          )}
          {line.kind !== 'CASH' && (
            <LineButton
              line={line}
              locked={locked}
              label={t(flat || planned.length > 0 ? 'statements.line.chooseOther' : 'statements.line.choose')}
              onPress={() => ask(line, 'flat')}
            />
          )}
          {line.kind === 'TRANSFER' && (
            <LineButton
              line={line}
              locked={locked}
              label={t('statements.line.split')}
              onPress={() => ask(line, 'split')}
            />
          )}
          {planned.length > 0 && (
            <LineButton
              line={line}
              locked={locked}
              label={t('statements.line.forget')}
              onPress={() => send(line, { kind: 'forget-flats', version: line.version })}
            />
          )}
        </>
      )}
      <LineButton
        line={line}
        locked={locked}
        label={t('statements.line.setAside')}
        onPress={() => ask(line, 'aside')}
      />
    </div>
  );
}
