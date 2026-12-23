'use client';

import {
  ApiError,
  changeRefusal,
  describeExpenseError,
  discardExpenseFile,
  expenseFieldErrors,
  expenseFieldText,
  newRequestKey,
  uploadExpenseFile,
  useExpense,
  useExpenseSettings,
  useSaveExpense,
  type ExpenseDetails,
} from '@hsp/shared/api';
import { todayIst } from '@hsp/shared/format';
import {
  checkExpense,
  EXPENSE_CATEGORIES,
  EXPENSE_FILE_LIMITS,
  EXPENSE_PAYMENT_MODES,
  expenseBody,
  expenseDateLimits,
  type ExpenseFormValues,
} from '@hsp/shared/validation';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FileUploadList } from '@/components/files/FileUploadList';
import { useFileUploads } from '@/components/files/useFileUploads';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { DateField } from '@/components/households/DateField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-46: enter a new expense, or change the one with this `id` (F-007 US-1, US-2, US-4). */
export function ExpenseFormScreen({ id }: { id?: string }) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t(id ? 'expenses.form.change' : 'expenses.new')}</h1>
      {id ? <ChangeExpense id={id} /> : <ExpenseForm />}
    </section>
  );
}

/** Waits for the present state of the expense, never one from the cache, and keeps it: what the person sees is what he changes (AC-4.7). */
function ChangeExpense({ id }: { id: string }) {
  const { t } = useTranslation();
  const query = useExpense(useHspClient(), id);
  const [opened, setOpened] = useState<ExpenseDetails | null>(null);
  if (!opened && query.data && query.isFetchedAfterMount && !query.isFetching) setOpened(query.data);
  const refusal = opened && changeRefusal(opened, todayIst());

  if (opened && !refusal) return <ExpenseForm expense={opened} />;
  if (!opened && !query.isError) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  return (
    <div className="flex flex-col items-start gap-3">
      <FormAlert>
        {refusal
          ? t(`errors.${refusal}`, { senderName: opened?.senderName ?? '' })
          : query.error instanceof ApiError && query.error.status === 404
            ? t('expenses.details.notFound')
            : describeExpenseError(query.error, t)}
      </FormAlert>
      <Link href={refusal ? `/expenses/${id}` : '/expenses'} className={buttonVariants({ variant: 'outline' })}>
        {t('common.back')}
      </Link>
    </div>
  );
}

const valuesOf = (e: ExpenseDetails | undefined): ExpenseFormValues => ({
  expenseDate: e?.expenseDate ?? todayIst(),
  category: e?.category ?? '',
  vendor: e?.vendor ?? '',
  amount: e?.amount ?? '',
  description: e?.description ?? '',
  billNumber: e?.billNumber ?? '',
  paymentMode: e?.paymentMode ?? '',
  paymentReference: e?.paymentReference ?? '',
});

/**
 * One request key per opened form, kept for every try, so a lost answer or a double click never enters an expense twice (AC-1.7). After a failed
 * save the values and the files stay (AC-1.8).
 */
function ExpenseForm({ expense }: { expense?: ExpenseDetails }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const save = useSaveExpense(client);
  const waits = useExpenseSettings(client).data?.approvalRequired === true;
  const [key] = useState(() => newRequestKey());
  const [form, setForm] = useState(() => valuesOf(expense));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const files = useFileUploads({
    limits: EXPENSE_FILE_LIMITS,
    initial: expense?.files ?? [],
    upload: (file) => uploadExpenseFile(client, file),
    discard: (fileId) => discardExpenseFile(client, fileId),
  });
  const today = todayIst();
  // also after success: the next page is on its way
  const locked = save.isPending || save.isSuccess;

  const forget = (field: string) =>
    setErrors((e) => Object.fromEntries(Object.entries(e).filter(([name]) => name !== field)));
  const set = (field: keyof ExpenseFormValues, value: string) => {
    setForm((f) => ({ ...f, [field]: value }));
    forget(field);
  };

  const submit = async () => {
    if (locked || files.busy) return;
    save.reset();
    // both answers at once: the fields to correct and the files that were not uploaded (B-058)
    const filesReady = files.confirmSave();
    const found = checkExpense(form, today);
    setErrors(found);
    if (!filesReady || Object.keys(found).length > 0) return;
    const body = expenseBody(form, files.fileIds);
    try {
      const saved = await save.mutateAsync(
        expense ? { id: expense.id, version: expense.version, form: body } : { key, form: body },
      );
      router.push(`/expenses/${saved.id}`);
    } catch (error) {
      setErrors(expenseFieldErrors(error));
    }
  };

  const text = (field: keyof ExpenseFormValues) => ({
    id: `expense-${field}`,
    autoComplete: 'off',
    value: form[field],
    error: errors[field] ? expenseFieldText(errors[field], t, today) : undefined,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => set(field, e.target.value),
  });
  const choice = (field: 'category' | 'paymentMode', label: string, options: { value: string; label: string }[]) => (
    <FormField
      id={`expense-${field}`}
      label={label}
      error={errors[field] ? expenseFieldText(errors[field], t, today) : undefined}
    >
      {(p) => (
        <NativeSelect {...p} value={form[field]} onChange={(e) => set(field, e.target.value)}>
          <option value="">{t('expenses.form.choose')}</option>
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </NativeSelect>
      )}
    </FormField>
  );
  const label = (field: string) => t(`expenses.fields.${field}`);
  const optional = (field: string) => t('expenses.form.optional', { field: label(field) });

  const failure = save.error;
  const savedAs = failure instanceof ApiError ? failure.details.expenseId : undefined;
  const elsewhere =
    typeof savedAs === 'string'
      ? { href: `/expenses/${savedAs}`, text: t('expenses.form.openSaved') }
      : expense && failure instanceof ApiError && failure.status === 409
        ? { href: `/expenses/${expense.id}`, text: t('expenses.form.openAgain') }
        : null;

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
    >
      <fieldset disabled={locked} className="contents">
        <Card>
          <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
            <DateField {...text('expenseDate')} label={label('expenseDate')} min={expenseDateLimits(today).min} />
            {choice(
              'category',
              label('category'),
              EXPENSE_CATEGORIES.map((c) => ({ value: c, label: t(`expenses.category.${c}`) })),
            )}
            <TextField {...text('vendor')} label={label('vendor')} hint={t('expenses.form.vendorHint')} />
            <TextField {...text('amount')} label={t('expenses.form.amount')} inputMode="decimal" />
            <div className="sm:col-span-2">
              <TextField {...text('description')} label={optional('description')} />
            </div>
            <TextField {...text('billNumber')} label={optional('billNumber')} />
            {choice(
              'paymentMode',
              optional('paymentMode'),
              EXPENSE_PAYMENT_MODES.map((m) => ({ value: m, label: t(`payments.mode.${m}`) })),
            )}
            <TextField {...text('paymentReference')} label={optional('paymentReference')} />
            <div className="sm:col-span-2">
              <FileUploadList
                label={t('expenses.form.files')}
                hint={t('expenses.form.filesHint', { max: EXPENSE_FILE_LIMITS.maxFiles, size: 5 })}
                accept="image/jpeg,image/png,application/pdf"
                limits={EXPENSE_FILE_LIMITS}
                items={files.items}
                saveRefused={files.saveRefused}
                error={errors.fileIds ? expenseFieldText(errors.fileIds, t, today) : undefined}
                disabled={locked}
                onAdd={(added) => {
                  forget('fileIds');
                  files.add(added);
                }}
                onRemove={(item) => {
                  forget('fileIds');
                  files.remove(item);
                }}
              />
            </div>
          </CardContent>
        </Card>
        {(Object.keys(errors).length > 0 || files.saveRefused) && <FormAlert>{t('expenses.form.fixErrors')}</FormAlert>}
        {failure && Object.keys(expenseFieldErrors(failure)).length === 0 && (
          <FormAlert>
            <p data-testid="expense-failure">{describeExpenseError(failure, t)}</p>
            {elsewhere && (
              <Link href={elsewhere.href} className="underline underline-offset-4">
                {elsewhere.text}
              </Link>
            )}
          </FormAlert>
        )}
        {files.busy && (
          <p role="status" className="text-muted-foreground text-sm">
            {t('expenses.form.waitForFiles')}
          </p>
        )}
        {waits && (
          <p className="text-sm font-medium" data-testid="will-wait">
            {t('expenses.form.willWait')}
          </p>
        )}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" disabled={files.busy}>
            {locked ? t('expenses.form.saving') : t('common.save')}
          </Button>
          <Link
            href={expense ? `/expenses/${expense.id}` : '/expenses'}
            className={buttonVariants({ variant: 'outline' })}
          >
            {t('common.cancel')}
          </Link>
        </div>
      </fieldset>
    </form>
  );
}
