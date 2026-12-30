'use client';

import {
  ApiError,
  describeError,
  fieldErrorTexts,
  useMe,
  useOpeningBalances,
  useSaveOpeningBalances,
  useWings,
  type OpeningBalanceRow,
  describeFailedRead,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { checkOpeningRow } from '@hsp/shared/validation';
import { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

const PAGE = 50;

interface Edit {
  owes: string;
  advance: string;
}

/**
 * S-32: the opening balance of every flat on one table (F-005 US-8). Typed values are kept in one map by flat, so they survive paging and the
 * search; "Save" sends only the flats that changed, and a server refusal is shown on its row.
 */
export function OpeningBalancesScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const query = useOpeningBalances(client);
  const canEdit = Boolean(me && hasPermission(me.permissions, 'PAYMENTS_MANAGE'));
  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('opening.title')}</h1>
      <BillingTabs />
      {query.data ? (
        <Editor
          rows={query.data.rows ?? []}
          asOn={query.data.asOn ?? ''}
          setupVersion={query.data.setupVersion}
          canEdit={canEdit}
        />
      ) : (
        <FormAlert>{describeFailedRead(query.error, t, t('opening.loadFailed'))}</FormAlert>
      )}
    </section>
  );
}

function Editor({
  rows,
  asOn: savedAsOn,
  setupVersion,
  canEdit,
}: {
  rows: OpeningBalanceRow[];
  asOn: string;
  setupVersion: number | undefined;
  canEdit: boolean;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const save = useSaveOpeningBalances(client);
  const [asOn, setAsOn] = useState(savedAsOn);
  // the date of the server wins after a save or a reload
  useEffect(() => setAsOn(savedAsOn), [savedAsOn]);
  const [edits, setEdits] = useState<Record<string, Edit>>({});
  const [search, setSearch] = useState('');
  const [wingId, setWingId] = useState('');
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const [page, setPage] = useState(0);
  const [rowErrors, setRowErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<{ tone: 'info' | 'error'; text: string } | null>(null);

  const shown = useMemo(() => {
    const q = search.trim().toLowerCase();
    return rows.filter(
      (r) =>
        (wingId === '' || r.wingId === wingId) &&
        (q === '' || `${r.flatLabel ?? ''} ${r.primaryOwnerName ?? ''}`.toLowerCase().includes(q)),
    );
  }, [rows, search, wingId]);
  const pages = Math.max(1, Math.ceil(shown.length / PAGE));
  const current = Math.min(page, pages - 1);
  const visible = shown.slice(current * PAGE, (current + 1) * PAGE);

  const valueOf = (r: OpeningBalanceRow): Edit =>
    edits[r.flatId ?? ''] ?? { owes: r.owes ?? '', advance: r.advance ?? '' };
  const change = (r: OpeningBalanceRow, patch: Partial<Edit>) => {
    const id = r.flatId ?? '';
    const next = { ...valueOf(r), ...patch };
    setEdits((e) => ({ ...e, [id]: next }));
    setRowErrors((e) => Object.fromEntries(Object.entries(e).filter(([k]) => k !== id)));
  };
  const changedRows = rows.filter((r) => {
    const e = edits[r.flatId ?? ''];
    return e !== undefined && (e.owes.trim() !== (r.owes ?? '') || e.advance.trim() !== (r.advance ?? ''));
  });
  const dateChanged = asOn !== savedAsOn;

  const submit = async () => {
    setMessage(null);
    const errors: Record<string, string> = {};
    for (const r of changedRows) {
      const c = checkOpeningRow(valueOf(r));
      const first = c.both ?? c.owes ?? c.advance;
      if (first) errors[r.flatId ?? ''] = t(first);
    }
    setRowErrors(errors);
    if (Object.keys(errors).length > 0) return;
    if (asOn === '') {
      setMessage({ tone: 'error', text: t('opening.needDate') });
      return;
    }
    if (changedRows.length === 0 && !dateChanged) {
      setMessage({ tone: 'info', text: t('opening.noChange') });
      return;
    }
    try {
      await save.mutateAsync({
        asOn,
        ...(setupVersion !== undefined && setupVersion !== null ? { setupVersion } : {}),
        rows: changedRows.map((r) => {
          const v = valueOf(r);
          return {
            flatId: r.flatId ?? '',
            ...(v.owes.trim() !== '' ? { owes: v.owes.trim() } : {}),
            ...(v.advance.trim() !== '' ? { advance: v.advance.trim() } : {}),
            ...(r.version !== undefined && r.version !== null ? { version: r.version } : {}),
          };
        }),
      });
      setEdits({});
      setMessage({
        tone: 'info',
        text: `${t('opening.saved')} ${t('opening.changed', { count: changedRows.length })}`,
      });
    } catch (error) {
      if (error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION') {
        setEdits({});
        setMessage({ tone: 'error', text: t('opening.conflict') });
        return;
      }
      const fields = fieldErrorTexts(error, t);
      const byRow: Record<string, string> = {};
      for (const [field, text] of Object.entries(fields)) {
        const m = /^rows\[(\d+)\]\./.exec(field);
        const row = m ? changedRows[Number(m[1])] : undefined;
        if (row) byRow[row.flatId ?? ''] = text;
      }
      if (Object.keys(byRow).length > 0) {
        setRowErrors(byRow);
        setMessage({ tone: 'error', text: t('opening.rowErrors') });
      } else setMessage({ tone: 'error', text: fields.asOn ?? describeError(error, t) });
    }
  };

  return (
    <div className="flex flex-col gap-4">
      <p className="text-muted-foreground text-sm">{t('opening.intro')}</p>
      {message && <FormAlert tone={message.tone === 'info' ? 'info' : undefined}>{message.text}</FormAlert>}
      <Card>
        <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
          <TextField
            id="opening-ason"
            type="date"
            label={t('opening.asOn')}
            hint={t('opening.asOnHint')}
            value={asOn}
            disabled={!canEdit}
            onChange={(e) => setAsOn(e.target.value)}
          />
          <FormField id="opening-wing" label={t('payments.filterWing')}>
            {(props) => (
              <NativeSelect
                {...props}
                value={wingId}
                onChange={(e) => {
                  setWingId(e.target.value);
                  setPage(0);
                }}
              >
                <option value="">{t('common.all')}</option>
                {(wings.data?.items ?? []).map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.code}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
          <TextField
            id="opening-search"
            label={t('opening.search')}
            placeholder={t('opening.searchPlaceholder')}
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
          />
        </CardContent>
      </Card>
      {rows.length === 0 ? (
        <p className="text-muted-foreground">{t('opening.empty')}</p>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t('opening.flat')}</TableHead>
              <TableHead>{t('opening.owner')}</TableHead>
              <TableHead>{t('opening.owes')}</TableHead>
              <TableHead>{t('opening.advance')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {visible.map((r) => {
              const v = valueOf(r);
              const error = rowErrors[r.flatId ?? ''];
              return (
                <TableRow key={r.flatId}>
                  <TableCell className="whitespace-nowrap">{r.flatLabel}</TableCell>
                  <TableCell className="[overflow-wrap:anywhere]">{r.primaryOwnerName ?? ''}</TableCell>
                  <TableCell>
                    <Input
                      inputMode="decimal"
                      aria-label={`${t('opening.owes')} ${r.flatLabel}`}
                      aria-invalid={error ? true : undefined}
                      disabled={!canEdit}
                      value={v.owes}
                      onChange={(e) => change(r, { owes: e.target.value })}
                    />
                  </TableCell>
                  <TableCell>
                    <Input
                      inputMode="decimal"
                      aria-label={`${t('opening.advance')} ${r.flatLabel}`}
                      aria-invalid={error ? true : undefined}
                      disabled={!canEdit}
                      value={v.advance}
                      onChange={(e) => change(r, { advance: e.target.value })}
                    />
                    {error && (
                      <p role="alert" className="text-destructive text-sm">
                        {error}
                      </p>
                    )}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      )}
      <div className="flex flex-wrap items-center gap-3">
        <Button variant="outline" disabled={current === 0} onClick={() => setPage(current - 1)}>
          {t('opening.previous')}
        </Button>
        <span data-testid="opening-page">{t('opening.page', { page: current + 1, pages })}</span>
        <Button variant="outline" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>
          {t('opening.next')}
        </Button>
        {canEdit && (
          <Button onClick={() => void submit()} disabled={save.isPending}>
            {save.isPending ? t('opening.saving') : t('opening.save')}
          </Button>
        )}
      </div>
    </div>
  );
}
