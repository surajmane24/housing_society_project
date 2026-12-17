'use client';

import {
  describeError,
  fieldErrorTexts,
  useCreateWing,
  useDeleteWing,
  useMe,
  useUpdateWing,
  useWings,
  type WingItem,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { nextSort, useListState } from '@hsp/shared/list';
import { wingSchema, type WingFormInput } from '@hsp/shared/validation';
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
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

const INITIAL = {};

/** S-11: the wings, with add, change and delete for a Society Admin (AC-3.1 to 3.5). */
export function WingsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const canEdit = Boolean(me && hasPermission(me.permissions, 'FLATS_EDIT'));
  const list = useListState<Record<string, string>>(INITIAL, { defaultSort: 'code,asc' });
  const wings = useWings(client, list.query);
  const remove = useDeleteWing(client);
  const [editing, setEditing] = useState<WingItem | 'new' | null>(null);
  const [failure, setFailure] = useState<unknown>(null);

  const run = (wing: WingItem) => {
    setFailure(null);
    remove.mutateAsync({ id: wing.id, version: wing.version }).catch(setFailure);
  };

  const columns: Column<WingItem>[] = [
    {
      key: 'code',
      header: t('wings.columns.code'),
      sortField: 'code',
      wrap: 'nowrap',
      cell: (w) => <span className="font-medium">{w.code}</span>,
    },
    { key: 'name', header: t('wings.columns.name'), sortField: 'name', cell: (w) => w.name ?? '' },
    { key: 'flats', header: t('wings.columns.flats'), cell: (w) => w.flatCount },
    {
      key: 'occupied',
      header: t('wings.columns.occupied'),
      stackOnSmall: true,
      stackLabel: true,
      wrap: 'nowrap',
      cell: (w) => w.occupiedFlatCount,
    },
    ...(canEdit
      ? [
          {
            key: 'actions',
            header: t('wings.columns.actions'),
            cell: (w: WingItem) => (
              <span className="flex flex-wrap gap-2">
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => setEditing(w)}
                  aria-label={`${t('wings.edit')} ${w.code}`}
                >
                  {t('wings.edit')}
                </Button>
                <ConfirmDialog
                  trigger={
                    <Button size="sm" variant="outline" aria-label={`${t('wings.delete')} ${w.code}`}>
                      {t('wings.delete')}
                    </Button>
                  }
                  title={t('wings.deleteTitle', { code: w.code })}
                  description={t('wings.deleteText')}
                  confirmLabel={t('wings.deleteConfirm')}
                  cancelLabel={t('common.cancel')}
                  onConfirm={() => run(w)}
                />
              </span>
            ),
          },
        ]
      : []),
  ];

  return (
    <div className="flex flex-col gap-4">
      {editing && (
        <WingForm
          key={editing === 'new' ? 'new' : editing.id}
          wing={editing === 'new' ? null : editing}
          onDone={() => setEditing(null)}
        />
      )}
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <ListPage
        title={t('wings.title')}
        action={canEdit && !editing ? <Button onClick={() => setEditing('new')}>{t('wings.add')}</Button> : undefined}
        columns={columns}
        rowKey={(w) => w.id}
        data={wings.data}
        isPending={wings.isPending}
        isFetching={wings.isFetching}
        error={wings.error}
        onRetry={() => void wings.refetch()}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={false}
        onClearFilters={list.reset}
        emptyText={t('wings.empty')}
        noMatchText={t('wings.noMatch')}
        loadFailedText={t('wings.loadFailed')}
      />
    </div>
  );
}

/** Add or change one wing. A new code for a wing that has flats changes their labels, so it asks first (AC-3.3). */
function WingForm({ wing, onDone }: { wing: WingItem | null; onDone: () => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const create = useCreateWing(client);
  const update = useUpdateWing(client, wing?.id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
  const [asking, setAsking] = useState<WingFormInput | null>(null);
  const form = useForm<WingFormInput>({
    resolver: zodResolver(wingSchema),
    defaultValues: { code: wing?.code ?? '', name: wing?.name ?? '' },
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const save = async (v: WingFormInput) => {
    setFailure(null);
    const name = v.name ? { name: v.name } : {};
    try {
      if (wing) await update.mutateAsync({ code: v.code, ...name, version: wing.version });
      else await create.mutateAsync({ code: v.code, ...name });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['code', 'name'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(error);
    }
  };
  const submit = form.handleSubmit((v) => {
    if (wing && wing.flatCount > 0 && v.code.trim() !== wing.code) setAsking(v);
    else void save(v);
  });

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-lg">{wing ? t('wings.form.editTitle') : t('wings.form.addTitle')}</CardTitle>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} noValidate className="flex flex-col gap-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField
              id="code"
              label={t('wings.form.code')}
              hint={t('wings.form.codeHint')}
              autoComplete="off"
              error={msg(errors.code?.message)}
              {...form.register('code')}
            />
            <TextField
              id="name"
              label={t('wings.form.name')}
              autoComplete="off"
              error={msg(errors.name?.message)}
              {...form.register('name')}
            />
          </div>
          {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? t('wings.form.saving') : t('wings.form.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('wings.form.cancel')}
            </Button>
          </div>
        </form>
        {wing && (
          <ConfirmDialog
            open={asking !== null}
            onOpenChange={(open) => !open && setAsking(null)}
            title={t('wings.relabelTitle')}
            description={t('wings.relabelText', {
              count: wing.flatCount,
              old: wing.code,
              new: asking?.code.trim() ?? '',
            })}
            confirmLabel={t('wings.relabelConfirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => {
              const v = asking;
              setAsking(null);
              if (v) void save(v);
            }}
          />
        )}
      </CardContent>
    </Card>
  );
}
