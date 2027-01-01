'use client';

import {
  describeError,
  useBankAccounts,
  useDeleteStatement,
  useStatements,
  type BankStatement,
  type StatementGap,
} from '@hsp/shared/api';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { PlainLine, WholeDates } from '@/components/text/PlainText';
import { Button, buttonVariants } from '@/components/ui/button';

const INITIAL = { bankAccountId: '' };
const dayBefore = (date: string) => {
  const d = new Date(`${date}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() - 1);
  return d.toISOString().slice(0, 10);
};

/** The gap just before this statement, for the first statement of the page that starts the day after it (AC-10.2). */
function gapBefore(statement: BankStatement, page: { items: BankStatement[]; gaps: StatementGap[] }) {
  const follows = (s: BankStatement, gap: StatementGap) =>
    s.bankAccount.id === gap.bankAccountId && Boolean(s.periodFrom) && dayBefore(s.periodFrom!) === gap.to;
  return page.gaps.find((gap) => follows(statement, gap) && page.items.find((s) => follows(s, gap)) === statement);
}

/** S-63: which statements were uploaded, newest first, what is still open in them, and days that none covers (US-10). */
export function BankStatementsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const list = useListState(INITIAL);
  const statements = useStatements(client, list.query);
  const accounts = useBankAccounts(client);
  const remove = useDeleteStatement(client);
  const [failure, setFailure] = useState<unknown>(null);

  const accountName = (a: { name: string; last4: string }) =>
    t('statements.accountName', { name: a.name, last4: a.last4 });
  const period = (s: BankStatement) =>
    s.periodFrom && s.periodTo
      ? t('statements.period', { from: formatDateOnly(s.periodFrom), to: formatDateOnly(s.periodTo) })
      : '';
  const number = (key: 'recorded' | 'alreadyRecorded' | 'setAside' | 'open'): Column<BankStatement> => ({
    key,
    header: t(`statements.list.${key}`),
    align: 'right',
    wrap: 'nowrap',
    wrapHeader: true,
    ...(key === 'open' ? {} : { stackOnSmall: true, stackLabel: true }),
    cell: (s) => (key === 'open' ? <strong>{s.counts.open}</strong> : s.counts[key]),
  });

  const columns: Column<BankStatement>[] = [
    {
      key: 'statement',
      header: t('statements.list.statement'),
      cell: (s) => (
        <div className="flex flex-col gap-0.5">
          <Link href={`/bank-statements/${s.id}`} className="font-medium underline underline-offset-4">
            {accountName(s.bankAccount)}
          </Link>
          <span>
            <WholeDates text={period(s)} />
          </span>
          <span className="text-muted-foreground text-xs">
            <PlainLine text={s.fileName} />
          </span>
          <span className="text-muted-foreground text-xs">
            {s.uploadedByName && `${s.uploadedByName}, `}
            {formatDateTime(s.uploadedAt)}
          </span>
        </div>
      ),
    },
    {
      key: 'lines',
      header: t('statements.list.lines'),
      align: 'right',
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (s) => s.lines,
    },
    {
      key: 'sum',
      header: t('statements.list.sum'),
      align: 'right',
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (s) => formatInr(s.linesSum),
    },
    number('recorded'),
    number('alreadyRecorded'),
    number('setAside'),
    number('open'),
    {
      key: 'actions',
      header: t('statements.list.actions'),
      wrap: 'words',
      // with a recorded line it stays (AC-10.3); the server decides
      cell: (s) =>
        s.counts.recorded === 0 && (
          <ConfirmDialog
            trigger={
              <Button
                size="sm"
                variant="outline"
                aria-label={`${t('statements.delete.button')}: ${accountName(s.bankAccount)} ${period(s)}`}
              >
                {t('statements.delete.button')}
              </Button>
            }
            title={t('statements.delete.title')}
            description={t('statements.delete.text', {
              account: accountName(s.bankAccount),
              period: period(s),
              count: s.lines,
            })}
            confirmLabel={t('statements.delete.confirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => {
              setFailure(null);
              remove.mutate({ id: s.id, version: s.version }, { onError: setFailure });
            }}
          />
        ),
    },
  ];

  const gapNote = (s: BankStatement) => {
    const gap = statements.data && gapBefore(s, statements.data);
    return gap ? (
      <span>
        <strong>{accountName(s.bankAccount)}</strong>:{' '}
        <WholeDates text={t('statements.gap', { from: formatDateOnly(gap.from), to: formatDateOnly(gap.to) })} />
      </span>
    ) : null;
  };

  return (
    <div className="flex flex-col gap-4">
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <ListPage
        title={t('statements.title')}
        action={
          <div className="flex flex-wrap gap-2">
            <Link href="/bank-statements/upload" className={buttonVariants()}>
              {t('statements.upload.button')}
            </Link>
            <Link href="/bank-statements/accounts" className={buttonVariants({ variant: 'outline' })}>
              {t('statements.accounts.title')}
            </Link>
            <Link href="/bank-statements/payers" className={buttonVariants({ variant: 'outline' })}>
              {t('statements.payers.title')}
            </Link>
          </div>
        }
        filters={
          <FilterBar>
            <SelectFilter
              id="bankAccountId"
              label={t('statements.filterAccount')}
              value={list.filters.bankAccountId}
              options={(accounts.data ?? []).map((a) => ({ value: a.id, label: accountName(a) }))}
              onChange={(v) => list.setFilter('bankAccountId', v)}
            />
          </FilterBar>
        }
        columns={columns}
        rowKey={(s) => s.id}
        noteBelow={gapNote}
        data={statements.data}
        isPending={statements.isPending}
        isFetching={statements.isFetching}
        error={statements.error}
        onRetry={() => void statements.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        emptyText={t('statements.empty')}
        noMatchText={t('statements.noMatch')}
        loadFailedText={t('statements.loadFailed')}
      />
    </div>
  );
}
