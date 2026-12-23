'use client';

import {
  ApiError,
  changeRefusal,
  describeError,
  describeExpenseError,
  downloadExpenseFile,
  expenseDetailRows,
  expenseHistoryRows,
  useCancelExpense,
  useDecideExpense,
  useDownloadExpenseFile,
  useExpense,
  type ExpenseDetails,
  type ExpenseFile,
  type ExpenseRow,
} from '@hsp/shared/api';
import { formatInr, isPicture, todayIst } from '@hsp/shared/format';
import { expenseReasonSchema } from '@hsp/shared/validation';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { ExpenseStatusBadge } from '@/components/expenses/ExpenseStatusBadge';
import { AuthImage } from '@/components/files/AuthImage';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { saveDownload } from '@/lib/saveDownload';

/**
 * S-47: one expense with its files and history; "Approve", "Reject", "Change" and "Cancel expense" when the server allows them (F-007 AC-2.6, 3.4,
 * US-4, US-6).
 */
export function ExpenseScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const query = useExpense(client, id);
  const cancel = useCancelExpense(client, id);
  /** The version behind the open dialog: a newer one that is read meanwhile is never approved, rejected or cancelled unseen (AC-4.7, 6.4). */
  const [seen, setSeen] = useState(0);
  const back = (
    <Link href="/expenses" className={buttonVariants({ variant: 'outline' })}>
      {t('expenses.details.back')}
    </Link>
  );

  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const e = query.data;
  if (!e)
    return (
      <div className="flex flex-col items-start gap-4">
        <FormAlert>
          {query.error instanceof ApiError && query.error.status === 404
            ? t('expenses.details.notFound')
            : describeError(query.error, t)}
        </FormAlert>
        {back}
      </div>
    );

  const cell = (r: ExpenseRow, value: React.ReactNode = r.value) => ({ ...r, value, testId: `expense-${r.key}` });
  const refusal = changeRefusal(e, todayIst());

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold [overflow-wrap:anywhere]" data-testid="expense-title">
        {e.vendor}
      </h1>
      <Card>
        <CardContent className="pt-6">
          <DetailsList
            rows={expenseDetailRows(e, t).map((r) =>
              cell(r, r.key === 'status' ? <ExpenseStatusBadge status={e.status} /> : r.value),
            )}
          />
        </CardContent>
      </Card>
      <BillFiles expense={e} />
      <Card>
        <CardContent className="flex flex-col gap-4 pt-6">
          <h2 className="text-lg font-semibold">{t('expenses.details.history')}</h2>
          <DetailsList rows={expenseHistoryRows(e, t).map((r) => cell(r))} />
        </CardContent>
      </Card>
      {refusal && refusal !== 'EXPENSE_CANCELLED' && (
        <p className="text-muted-foreground text-sm" data-testid="change-refusal">
          {t(`errors.${refusal}`, { senderName: e.senderName ?? '' })}
        </p>
      )}
      <Decision expense={e} />
      <div className="flex flex-wrap gap-3">
        {e.allowed.change && (
          <Link href={`/expenses/${id}/edit`} className={buttonVariants()}>
            {t('expenses.details.change')}
          </Link>
        )}
        {e.allowed.cancel && (
          <CancelBillsDialog
            trigger={<Button variant="outline">{t('expenses.details.cancel')}</Button>}
            title={t('expenses.details.cancelTitle')}
            text={t('expenses.details.cancelText')}
            confirmLabel={t('expenses.details.cancel')}
            keepLabel={t('expenses.details.keep')}
            reasonSchema={expenseReasonSchema}
            describe={(error) => describeExpenseError(error, t)}
            onOpen={() => setSeen(e.version)}
            onConfirm={(reason) => cancel.mutateAsync({ reason, version: seen })}
          />
        )}
        {back}
      </div>
    </section>
  );
}

/** US-6: the decision of a second person, or who has to take it. A refusal stays on the page, because the buttons go away with the new state. */
function Decision({ expense }: { expense: ExpenseDetails }) {
  const { t } = useTranslation();
  const decide = useDecideExpense(useHspClient(), expense.id);
  const [seen, setSeen] = useState(0);
  const refused = decide.error instanceof ApiError && decide.error.status === 409;
  const onOpen = () => {
    decide.reset();
    setSeen(expense.version);
  };

  return (
    <>
      {decide.isError && (refused || decide.variables?.decision === 'approve') && (
        <FormAlert>
          <p data-testid="decision-failure">{describeExpenseError(decide.error, t)}</p>
        </FormAlert>
      )}
      {expense.waitingFor === 'OTHERS' && (
        <p className="text-sm font-medium" data-testid="waiting-for">
          {t('expenses.details.waitingForOthers')}
        </p>
      )}
      {expense.allowed.decide && (
        <div className="flex flex-wrap gap-3">
          <ConfirmDialog
            trigger={<Button disabled={decide.isPending}>{t('expenses.details.approve')}</Button>}
            onOpenChange={(open) => open && onOpen()}
            title={t('expenses.details.approveTitle')}
            description={t('expenses.details.approveText', {
              vendor: expense.vendor,
              amount: formatInr(expense.amount),
            })}
            confirmLabel={t('expenses.details.approve')}
            cancelLabel={t('expenses.details.undecided')}
            onConfirm={() => decide.mutate({ decision: 'approve', version: seen })}
          />
          <CancelBillsDialog
            trigger={
              <Button variant="outline" disabled={decide.isPending}>
                {t('expenses.details.reject')}
              </Button>
            }
            title={t('expenses.details.rejectTitle')}
            text={t('expenses.details.rejectText', { name: expense.senderName ?? '' })}
            confirmLabel={t('expenses.details.reject')}
            keepLabel={t('expenses.details.undecided')}
            reasonLabel={t('expenses.details.rejectLabel')}
            reasonSchema={expenseReasonSchema}
            describe={(error) => describeExpenseError(error, t)}
            onOpen={onOpen}
            onConfirm={async (reason) => {
              try {
                await decide.mutateAsync({ decision: 'reject', version: seen, reason });
              } catch (error) {
                // he has to look at the expense again: the dialog closes and the page says why
                if (!(error instanceof ApiError && error.status === 409)) throw error;
              }
            }}
          />
        </div>
      )}
    </>
  );
}

function BillFiles({ expense }: { expense: ExpenseDetails }) {
  const { t } = useTranslation();
  return (
    <Card>
      <CardContent className="flex flex-col gap-4 pt-6">
        <h2 className="text-lg font-semibold">{t('expenses.details.files')}</h2>
        {expense.files.length === 0 ? (
          <p className="text-muted-foreground">{t('expenses.details.noFiles')}</p>
        ) : (
          <ul className="flex flex-col gap-6">
            {expense.files.map((file, index) => (
              <BillFile key={file.id} expenseId={expense.id} file={file} number={index + 1} />
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  );
}

/** A picture is shown on the page; a PDF is only downloaded, never shown inside HSP (AC-2.6). */
function BillFile({ expenseId, file, number }: { expenseId: string; file: ExpenseFile; number: number }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const download = useDownloadExpenseFile(client, expenseId);
  const name = t(isPicture(file.kind) ? 'files.picture' : 'files.pdf', { number });
  return (
    <li className="flex flex-col items-start gap-2" data-testid={`file-${number}`}>
      <p className="font-medium">{name}</p>
      {isPicture(file.kind) && (
        <AuthImage
          fileKey={[expenseId, file.id]}
          kind={file.kind}
          alt={name}
          load={() => downloadExpenseFile(client, expenseId, file.id)}
        />
      )}
      <Button
        variant="outline"
        size="sm"
        disabled={download.isPending}
        aria-label={t('files.downloadNamed', { name })}
        onClick={() => download.mutate(file.id, { onSuccess: saveDownload })}
      >
        {t('files.download')}
      </Button>
      {download.isError && <FormAlert>{t('files.notShown')}</FormAlert>}
    </li>
  );
}
