'use client';

import {
  ApiError,
  describeError,
  STATEMENT_SEARCH_MAX,
  STATEMENT_TABS,
  useLineAction,
  useMatchStatement,
  useStatement,
  useStatementLines,
  type BankStatement,
  type LineAction,
  type StatementCounts,
  type StatementLine,
  type StatementTab,
} from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { nextSort, pageCount, useListState } from '@hsp/shared/list';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { CountTabs } from '@/components/list/CountTabs';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SearchFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { Loaded } from '@/components/list/Loaded';
import { BackToStatements } from '@/components/statements/BackToStatements';
import { PlainLine, WholeDates } from '@/components/text/PlainText';
import { ActionsCell, BankCell, DateCell, FlatCell, type LineHandlers } from './LineCells';
import { LineDialog } from './LineDialogs';
import { tabOf, type LineDialogKind } from './lineParts';
import { RecordPanel } from './RecordPanel';

const COUNT_OF: Record<StatementTab, keyof StatementCounts> = {
  MATCHED: 'matched',
  CHECK: 'check',
  NO_MATCH: 'noMatch',
  DONE: 'done',
  SET_ASIDE: 'setAside',
};
const INITIAL = { search: '' };

/**
 * S-65: one statement with its lines (US-5 to US-7). The lines are matched once when it opens, with the payments, flats and owners of that moment; then they
 * are read. What a line is for and whether it is ready is said by the server alone.
 */
export function StatementScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const { mutateAsync: matchLines } = useMatchStatement(client);
  const [opening, setOpening] = useState<{ done: boolean; error?: unknown }>({ done: false });
  useEffect(() => {
    let here = true;
    matchLines(id).then(
      () => here && setOpening({ done: true }),
      (error: unknown) => here && setOpening({ done: true, error }),
    );
    return () => {
      here = false;
    };
  }, [id, matchLines]);
  const statement = useStatement(client, id, opening.done);
  const notFound = opening.error instanceof ApiError && opening.error.status === 404;

  return (
    <div className="flex flex-col gap-4">
      <div className="flex justify-end">
        <BackToStatements />
      </div>
      {!opening.done ? (
        <p role="status" className="text-muted-foreground">
          {t('statements.screen.checking')}
        </p>
      ) : (
        <>
          {Boolean(opening.error) && !notFound && (
            <FormAlert tone="info">
              {t('statements.screen.notChecked')} {describeError(opening.error, t)}
            </FormAlert>
          )}
          {statement.data ? (
            // numbers that could not be read again never take the screen away: a recording or a dialog may be open in it
            <>
              {statement.isError && <FormAlert>{describeError(statement.error, t)}</FormAlert>}
              <Statement statement={statement.data} />
            </>
          ) : (
            <Loaded query={statement} failedText={t('statements.screen.loadFailed')}>
              {() => null}
            </Loaded>
          )}
        </>
      )}
    </div>
  );
}

function Statement({ statement }: { statement: BankStatement }) {
  const { t } = useTranslation();
  const { bankAccount, periodFrom, periodTo } = statement;
  const [running, setRunning] = useState(false);
  return (
    <>
      <header className="flex flex-col gap-1">
        <h1 className="text-2xl font-semibold [overflow-wrap:anywhere]">
          {t('statements.accountName', { name: bankAccount.name, last4: bankAccount.last4 })}
        </h1>
        {periodFrom && periodTo && (
          <p>
            <WholeDates
              text={t('statements.period', { from: formatDateOnly(periodFrom), to: formatDateOnly(periodTo) })}
            />
          </p>
        )}
        <p data-testid="statement-sum">
          {t('statements.counts.withSum', { count: statement.lines, sum: formatInr(statement.linesSum) })}
        </p>
        <p className="text-muted-foreground text-sm">
          <PlainLine text={statement.fileName} />
        </p>
        {statement.alreadyKnownAtUpload > 0 && (
          <p className="text-sm">{t('statements.counts.known', { count: statement.alreadyKnownAtUpload })}</p>
        )}
      </header>
      {statement.lines === 0 ? (
        <FormAlert tone="info">{t('statements.screen.noNewLine')}</FormAlert>
      ) : (
        <>
          <RecordPanel statement={statement} onRunning={setRunning} />
          <Lines statement={statement} locked={running} />
        </>
      )}
    </>
  );
}

/** The first thing that a person wants to see when he opens the statement: what is ready, else what is open. */
const firstTab = (counts: StatementCounts) => STATEMENT_TABS.find((tab) => counts[COUNT_OF[tab]] > 0) ?? 'MATCHED';

function Lines({ statement, locked }: { statement: BankStatement; locked: boolean }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [tab, setTab] = useState<StatementTab>(() => firstTab(statement.counts));
  const list = useListState(INITIAL, { defaultSort: 'date,asc' });
  const lines = useStatementLines(client, statement.id, { ...list.query, tab });
  const change = useLineAction(client);
  const [dialog, setDialog] = useState<{ line: StatementLine; kind: LineDialogKind } | null>(null);
  const [failed, setFailed] = useState<{ line: StatementLine; error: unknown } | null>(null);
  const [notice, setNotice] = useState('');
  const box = useRef<HTMLDivElement>(null);
  /** The row whose button was pressed: when the row goes away, the one that takes its place gets the focus. */
  const pressedRow = useRef<number | null>(null);

  const { data } = lines;
  const { page, size, setPage } = list;
  // the last line of the last page has moved to another tab
  const beyond = data && data.items.length === 0 && data.totalItems > 0 && page > 0;
  useEffect(() => {
    if (beyond) setPage(pageCount(data.totalItems, size) - 1);
  }, [beyond, data, size, setPage]);
  useEffect(() => {
    const row = pressedRow.current;
    if (row === null || lines.isFetching || document.activeElement !== document.body) return;
    pressedRow.current = null;
    const rows = box.current?.querySelectorAll('tbody tr') ?? [];
    const next = [...(rows[Math.min(row, rows.length - 1)]?.querySelectorAll<HTMLElement>('button, input, a') ?? [])];
    (next.find((e) => e.offsetParent !== null) ?? box.current)?.focus({ preventScroll: true });
  }, [lines.isFetching, data]);

  const send = async (line: StatementLine, action: LineAction) => {
    if (change.isPending) return;
    setFailed(null);
    setNotice('');
    pressedRow.current = data?.items.findIndex((l) => l.id === line.id) ?? null;
    try {
      const now = await change.mutateAsync({ id: line.id, action });
      setDialog(null);
      const values = { date: formatDateOnly(now.date), amount: formatInr(now.amount) };
      setNotice(
        tabOf(now) === tabOf(line)
          ? t('statements.line.saved', values)
          : t('statements.line.moved', { ...values, tab: t(`statements.tab.${tabOf(now)}`) }),
      );
    } catch (error) {
      setFailed({ line, error });
    }
  };
  const handlers: LineHandlers = {
    statementId: statement.id,
    locked,
    ask: (line, kind) => {
      setFailed(null);
      setNotice('');
      setDialog({ line, kind });
    },
    send: (line, action) => void send(line, action),
    failureOf: (line) => (!dialog && failed?.line.id === line.id ? failed.error : undefined),
  };
  const failedElsewhere = failed && !dialog && !data?.items.some((l) => l.id === failed.line.id);

  const columns: Column<StatementLine>[] = [
    {
      key: 'date',
      header: t('statements.columns.date'),
      sortField: 'date',
      wrap: 'nowrap',
      cell: (line) => <DateCell line={line} {...handlers} />,
    },
    {
      key: 'amount',
      header: t('statements.columns.amount'),
      sortField: 'amount',
      align: 'right',
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (line) => <span className="text-foreground text-base font-semibold">{formatInr(line.amount)}</span>,
    },
    {
      key: 'bank',
      header: t('statements.columns.text'),
      stackOnSmall: true,
      cell: (line) => <BankCell line={line} {...handlers} />,
    },
    {
      key: 'flat',
      header: t('statements.payers.flat'),
      stackOnSmall: true,
      wrap: 'words',
      cell: (line) => <FlatCell line={line} {...handlers} />,
    },
    {
      key: 'actions',
      header: t('statements.list.actions'),
      stackOnSmall: true,
      wrap: 'words',
      cell: (line) => <ActionsCell line={line} {...handlers} />,
    },
  ];

  return (
    <div ref={box} tabIndex={-1} className="outline-none [&_td]:align-top" data-testid="statement-lines">
      <p role="status" className="text-sm" data-testid="line-notice">
        {notice}
      </p>
      {failedElsewhere && <FormAlert>{describeError(failed.error, t)}</FormAlert>}
      <ListPage
        title={t('statements.screen.lines')}
        filters={
          <>
            <CountTabs
              label={t('statements.screen.tabs')}
              tabs={STATEMENT_TABS.map((key) => ({
                key,
                label: t(`statements.tab.${key}`),
                count: statement.counts[COUNT_OF[key]],
              }))}
              value={tab}
              onChange={(next) => {
                setTab(next);
                setPage(0);
                setNotice('');
                setFailed(null);
              }}
            />
            <FilterBar>
              <SearchFilter
                id="search"
                label={t('common.search')}
                placeholder={t('statements.screen.searchPlaceholder')}
                maxLength={STATEMENT_SEARCH_MAX}
                value={list.filters.search}
                onChange={(v) => list.setFilter('search', v)}
              />
            </FilterBar>
            {tab === 'MATCHED' && statement.counts.matched > 0 && (
              <p className="text-muted-foreground text-sm">{t('statements.screen.tickHint')}</p>
            )}
          </>
        }
        columns={columns}
        rowKey={(line) => line.id}
        data={data}
        isPending={lines.isPending}
        isFetching={lines.isFetching}
        error={lines.error}
        onRetry={() => void lines.refetch()}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        page={page}
        size={size}
        onPage={setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        emptyText={t('statements.screen.emptyTab')}
        noMatchText={t('statements.screen.noneFound')}
        loadFailedText={t('statements.screen.linesFailed')}
      />
      {dialog && (
        <LineDialog
          key={`${dialog.line.id}-${dialog.kind}`}
          kind={dialog.kind}
          line={dialog.line}
          busy={change.isPending}
          failure={failed?.error ?? null}
          onSend={(action) => void send(dialog.line, action)}
          onClose={() => {
            setDialog(null);
            setFailed(null);
          }}
        />
      )}
    </div>
  );
}
