import type { StatementLine, StatementLineState, StatementTab } from '@hsp/shared/api';
import { paise } from '@hsp/shared/validation';
import type { HandedOver } from '@/lib/paymentHandOver';

/** What a person can ask for in a dialog about one line. */
export type LineDialogKind = 'flat' | 'split' | 'reference' | 'name' | 'aside';

/** The flats that a person chose and that no payment stands for yet; more than one: the line is divided. */
export const plannedParts = (line: StatementLine) => line.parts.filter((p) => p.status === 'PLANNED');
export const isDivided = (line: StatementLine) => plannedParts(line).length > 1;
/** The one flat this line is for now, by HSP or by a person. */
export const onlyFlat = (line: StatementLine) =>
  isDivided(line) ? undefined : (plannedParts(line)[0]?.flat ?? line.flat);
export const usedReference = (line: StatementLine) => line.referenceTyped ?? line.reference;

/**
 * Whether the server counted earlier ticked lines of this statement for the same flat (AC-5.7): then what the amount does is not simply "dues less
 * amount", and the line has to say so.
 */
export function effectCountsOthers({ effect, openAmount }: StatementLine): boolean {
  const dues = paise(effect?.duesNow ?? '');
  const amount = paise(openAmount ?? '');
  const shown = paise(effect?.amount ?? '0');
  if (!effect || dues === null || amount === null || shown === null) return false;
  const left = effect.kind === 'LEAVES_OPEN' ? shown : effect.kind === 'ADVANCE' ? -shown : BigInt(0);
  return dues - amount !== left;
}

const OPEN: readonly StatementLineState[] = ['MATCHED', 'CHECK', 'NO_MATCH'];
/** A flat, a reference and a name can be changed; the server refuses it for any other line. */
export const isOpen = (line: StatementLine) => OPEN.includes(line.state);

const TAB_OF: Record<StatementLineState, StatementTab> = {
  MATCHED: 'MATCHED',
  CHECK: 'CHECK',
  NO_MATCH: 'NO_MATCH',
  DATE_NOT_ALLOWED: 'NO_MATCH',
  RECORDED: 'DONE',
  ALREADY_RECORDED: 'DONE',
  SET_ASIDE: 'SET_ASIDE',
};
export const tabOf = (line: StatementLine) => TAB_OF[line.state];

/** What the statement says of a cheque, for the form "Record payment" (AC-6.5); the cheque date and the bank are not in it. */
export const chequeForm = (line: StatementLine): HandedOver => ({
  amount: line.openAmount,
  receivedOn: line.date,
  mode: 'CHEQUE',
  ...(line.chequeNumber ? { chequeNumber: line.chequeNumber } : {}),
});
