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
  useDownloadExpenseFile,
  useExpense,
  type ExpenseDetails,
  type ExpenseFile,
  type ExpenseRow,
} from '@hsp/shared/api';
import { isPicture, todayIst } from '@hsp/shared/format';
import { expenseReasonSchema } from '@hsp/shared/validation';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { ExpenseStatusBadge } from '@/components/expenses/ExpenseStatusBadge';
import { AuthImage } from '@/components/files/AuthImage';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { saveDownload } from '@/lib/saveDownload';

/** S-47: one expense with its files and history; "Change" and "Cancel expense" when the server allows them (F-007 AC-2.6, 3.4, US-4). */
export function ExpenseScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const query = useExpense(client, id);
  const cancel = useCancelExpense(client, id);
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
            onConfirm={(reason) => cancel.mutateAsync({ reason, version: e.version })}
          />
        )}
        {back}
      </div>
    </section>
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
