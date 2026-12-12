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
import { useListState } from '@hsp/shared/list';
import { wingSchema, type WingFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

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

  const ask = (w: WingItem) =>
    confirmAction({
      title: t('wings.deleteTitle', { code: w.code }),
      text: t('wings.deleteText'),
      confirmLabel: t('wings.deleteConfirm'),
      cancelLabel: t('common.cancel'),
      onConfirm: () => {
        setFailure(null);
        remove.mutateAsync({ id: w.id, version: w.version }).catch(setFailure);
      },
    });

  return (
    <ListScreen<WingItem>
      title={t('wings.title')}
      action={
        canEdit && !editing ? (
          <Button testID="wing-add" label={t('wings.add')} onPress={() => setEditing('new')} />
        ) : undefined
      }
      filters={
        <>
          {editing ? (
            <WingForm
              key={editing === 'new' ? 'new' : editing.id}
              wing={editing === 'new' ? null : editing}
              onDone={() => setEditing(null)}
            />
          ) : null}
          {failure !== null ? <FormAlert>{describeError(failure, t)}</FormAlert> : null}
        </>
      }
      sortOptions={[
        { field: 'code', label: t('wings.columns.code') },
        { field: 'name', label: t('wings.columns.name') },
      ]}
      sort={list.sort}
      onSort={(field) => list.setSort(list.sort === `${field},asc` ? `${field},desc` : `${field},asc`)}
      renderRow={(w) => (
        <View testID={`wing-${w.code}`} style={styles.row}>
          <Text style={styles.name}>{w.name ? `${w.code} – ${w.name}` : w.code}</Text>
          <Text style={styles.muted}>
            {t('wings.columns.flats')}: {w.flatCount} · {t('wings.columns.occupied')}: {w.occupiedFlatCount}
          </Text>
          {canEdit ? (
            <View style={styles.actions}>
              <Button
                testID={`wing-edit-${w.code}`}
                variant="outline"
                label={`${t('wings.edit')} ${w.code}`}
                onPress={() => setEditing(w)}
              />
              <Button
                testID={`wing-delete-${w.code}`}
                variant="outline"
                label={`${t('wings.delete')} ${w.code}`}
                onPress={() => ask(w)}
              />
            </View>
          ) : null}
        </View>
      )}
      rowKey={(w) => w.id}
      data={wings.data}
      isPending={wings.isPending}
      error={wings.error}
      onRetry={() => void wings.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={false}
      onClearFilters={list.reset}
      emptyText={t('wings.empty')}
      noMatchText={t('wings.noMatch')}
      loadFailedText={t('wings.loadFailed')}
    />
  );
}

/** Add or change one wing. A new code for a wing that has flats changes their labels, so it asks first (AC-3.3). */
function WingForm({ wing, onDone }: { wing: WingItem | null; onDone: () => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const create = useCreateWing(client);
  const update = useUpdateWing(client, wing?.id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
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
  const submit = form.handleSubmit(async (v) => {
    if (wing && wing.flatCount > 0 && v.code.trim() !== wing.code) {
      confirmAction({
        title: t('wings.relabelTitle'),
        text: t('wings.relabelText', { count: wing.flatCount, old: wing.code, new: v.code.trim() }),
        confirmLabel: t('wings.relabelConfirm'),
        cancelLabel: t('common.cancel'),
        onConfirm: () => void save(v),
      });
      return;
    }
    await save(v);
  });

  return (
    <View style={styles.form}>
      <Text style={styles.name}>{wing ? t('wings.form.editTitle') : t('wings.form.addTitle')}</Text>
      <Controller
        control={form.control}
        name="code"
        render={({ field }) => (
          <TextField
            testID="wing-code"
            label={t('wings.form.code')}
            autoCapitalize="characters"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.code?.message)}
          />
        )}
      />
      <Text style={styles.muted}>{t('wings.form.codeHint')}</Text>
      <Controller
        control={form.control}
        name="name"
        render={({ field }) => (
          <TextField
            testID="wing-name"
            label={t('wings.form.name')}
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.name?.message)}
          />
        )}
      />
      {failure !== null ? <FormAlert>{describeError(failure, t)}</FormAlert> : null}
      <Button
        testID="wing-save"
        label={form.formState.isSubmitting ? t('wings.form.saving') : t('wings.form.save')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button testID="wing-cancel" variant="outline" label={t('wings.form.cancel')} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 6 },
  actions: { gap: 8 },
  form: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 12 },
});
