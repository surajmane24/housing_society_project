'use client';

import {
  describeError,
  fieldErrorTexts,
  useBankAccounts,
  useCreateBankAccount,
  useDeleteBankAccount,
  useUpdateBankAccount,
  type BankAccount,
} from '@hsp/shared/api';
import { bankAccountSchema, type BankAccountFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import type { Column } from '@/components/list/DataTable';
import { ListPage } from '@/components/list/ListPage';
import { BackToStatements } from '@/components/statements/BackToStatements';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

/** S-66: the bank accounts of the society with a short name and the last 4 digits, never the whole number (US-1). */
export function BankAccountsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const accounts = useBankAccounts(client);
  const update = useUpdateBankAccount(client);
  const remove = useDeleteBankAccount(client);
  const [editing, setEditing] = useState<BankAccount | 'new' | null>(null);
  const [failure, setFailure] = useState<unknown>(null);

  const change = (a: BankAccount, active: boolean) => {
    setFailure(null);
    const input = { name: a.name, last4: a.last4, active, version: a.version };
    update.mutate({ id: a.id, input }, { onError: setFailure });
  };
  const button = (a: BankAccount, text: string, onClick?: () => void) => (
    <Button size="sm" variant="outline" aria-label={`${text}: ${a.name}`} {...(onClick ? { onClick } : {})}>
      {text}
    </Button>
  );

  const columns: Column<BankAccount>[] = [
    {
      key: 'name',
      header: t('statements.accounts.name'),
      cell: (a) => <span className="font-medium">{a.name}</span>,
    },
    {
      key: 'last4',
      header: t('statements.accounts.last4Column'),
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (a) => a.last4,
    },
    {
      key: 'statements',
      header: t('statements.accounts.statements'),
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (a) => a.statements,
    },
    {
      key: 'status',
      header: t('statements.accounts.status'),
      wrap: 'words',
      stackOnSmall: true,
      cell: (a) => t(a.active ? 'statements.accounts.on' : 'statements.accounts.off'),
    },
    {
      key: 'actions',
      header: t('statements.accounts.actions'),
      cell: (a) => (
        <span className="flex flex-wrap gap-2">
          {button(a, t('statements.accounts.edit'), () => setEditing(a))}
          {a.active ? (
            <ConfirmDialog
              trigger={button(a, t('statements.accounts.switchOff'))}
              title={t('statements.accounts.switchOffTitle', { name: a.name })}
              description={t('statements.accounts.switchOffText')}
              confirmLabel={t('statements.accounts.switchOff')}
              cancelLabel={t('common.cancel')}
              onConfirm={() => change(a, false)}
            />
          ) : (
            button(a, t('statements.accounts.switchOn'), () => change(a, true))
          )}
          {a.statements === 0 && (
            <ConfirmDialog
              trigger={button(a, t('statements.accounts.delete'))}
              title={t('statements.accounts.deleteTitle', { name: a.name })}
              description={t('statements.accounts.deleteText')}
              confirmLabel={t('statements.accounts.deleteConfirm')}
              cancelLabel={t('common.cancel')}
              onConfirm={() => {
                setFailure(null);
                remove.mutate({ id: a.id, version: a.version }, { onError: setFailure });
              }}
            />
          )}
        </span>
      ),
    },
  ];
  const items = accounts.data;

  return (
    <div className="flex flex-col gap-4">
      {editing && (
        <BankAccountForm
          key={editing === 'new' ? 'new' : editing.id}
          account={editing === 'new' ? null : editing}
          onDone={() => setEditing(null)}
        />
      )}
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <ListPage
        title={t('statements.accounts.title')}
        action={
          <div className="flex flex-wrap gap-2">
            {!editing && <Button onClick={() => setEditing('new')}>{t('statements.accounts.add')}</Button>}
            <BackToStatements />
          </div>
        }
        columns={columns}
        rowKey={(a) => a.id}
        data={items && { items, totalItems: items.length }}
        isPending={accounts.isPending}
        isFetching={accounts.isFetching}
        error={accounts.error}
        onRetry={() => void accounts.refetch()}
        page={0}
        size={Math.max(1, items?.length ?? 1)}
        onPage={() => undefined}
        hasFilters={false}
        onClearFilters={() => undefined}
        emptyText={t('statements.accounts.empty')}
        noMatchText={t('statements.accounts.empty')}
        loadFailedText={t('statements.accounts.loadFailed')}
      />
    </div>
  );
}

/** Add or change one bank account (AC-1.1, AC-1.2). */
function BankAccountForm({ account, onDone }: { account: BankAccount | null; onDone: () => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const create = useCreateBankAccount(client);
  const update = useUpdateBankAccount(client);
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<BankAccountFormInput>({
    resolver: zodResolver(bankAccountSchema),
    defaultValues: { name: account?.name ?? '', last4: account?.last4 ?? '' },
  });
  const { errors, isSubmitting } = form.formState;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const save = form.handleSubmit(async (v) => {
    setFailure(null);
    try {
      if (account)
        await update.mutateAsync({ id: account.id, input: { ...v, active: account.active, version: account.version } });
      else await create.mutateAsync(v);
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'last4'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] }, { shouldFocus: true });
      }
      if (!fields.name && !fields.last4) setFailure(error);
    }
  });

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-lg">
          {t(account ? 'statements.accounts.editTitle' : 'statements.accounts.addTitle')}
        </CardTitle>
      </CardHeader>
      <CardContent>
        <form onSubmit={save} noValidate className="flex flex-col gap-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField
              id="name"
              label={t('statements.accounts.name')}
              hint={t('statements.accounts.nameHint')}
              autoComplete="off"
              autoFocus
              error={msg(errors.name?.message)}
              {...form.register('name')}
            />
            <TextField
              id="last4"
              label={t('statements.accounts.last4')}
              hint={t('statements.accounts.last4Hint')}
              autoComplete="off"
              inputMode="numeric"
              maxLength={4}
              error={msg(errors.last4?.message)}
              {...form.register('last4')}
            />
          </div>
          {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={isSubmitting}>
              {t(isSubmitting ? 'statements.accounts.saving' : 'common.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('common.cancel')}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
