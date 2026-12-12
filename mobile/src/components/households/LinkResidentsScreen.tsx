import {
  ApiError,
  describeError,
  useConfirmProposals,
  useFlats,
  useProposals,
  type ConfirmItem,
  type Proposal,
} from '@hsp/shared/api';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Choice = { flatId: string; label: string };

/** S-16 on the phone (US-10): the people with a resident role and no flat link, each with the flat that matches the old text. Confirming changes no access. */
export function LinkResidentsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const [page, setPage] = useState(0);
  const proposals = useProposals(client, page);
  const confirm = useConfirmProposals(client);
  const [chosen, setChosen] = useState<Record<string, Choice>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [done, setDone] = useState<number | null>(null);

  const itemFor = (p: Proposal): ConfirmItem | null => {
    const flat =
      chosen[p.memberId] ?? (p.proposedFlat ? { flatId: p.proposedFlat.id, label: p.proposedFlat.label } : null);
    return flat
      ? {
          memberId: p.memberId,
          memberVersion: p.memberVersion,
          flatId: flat.flatId,
          relation: p.proposedRelation,
          household: p.proposedHousehold,
        }
      : null;
  };
  const send = (items: ConfirmItem[]) => {
    setFailure(null);
    setDone(null);
    confirm.mutateAsync({ items }).then((r) => {
      setDone(r.linked);
      setChosen({});
    }, setFailure);
  };
  const rows = proposals.data?.items ?? [];
  const ready = rows.map(itemFor).filter((i): i is ConfirmItem => i !== null);
  const size = proposals.data?.size ?? 20;
  const total = proposals.data?.totalItems ?? 0;
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('linkResidents.title')}
      </Text>
      <Text style={styles.muted}>{t('linkResidents.intro')}</Text>
      {proposals.isPending ? <Text style={styles.muted}>{t('common.loading')}</Text> : null}
      {!proposals.isPending && !proposals.data ? (
        <>
          <FormAlert>{proposals.error ? describeError(proposals.error, t) : t('linkResidents.loadFailed')}</FormAlert>
          <Button
            testID="link-retry"
            variant="outline"
            label={t('common.tryAgain')}
            onPress={() => void proposals.refetch()}
          />
        </>
      ) : null}
      {done !== null ? <FormAlert tone="info">{t('linkResidents.done', { count: done })}</FormAlert> : null}
      {failure !== null ? (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION'
            ? t('linkResidents.conflict')
            : describeError(failure, t)}
        </FormAlert>
      ) : null}
      {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION' ? (
        <Button
          testID="link-reload"
          variant="outline"
          label={t('linkResidents.reload')}
          onPress={() => {
            setFailure(null);
            void proposals.refetch();
          }}
        />
      ) : null}
      {proposals.data && rows.length === 0 ? <Text testID="link-empty">{t('linkResidents.empty')}</Text> : null}
      {rows.length > 0 ? (
        <Button
          testID="confirm-all"
          label={t('linkResidents.confirmAll')}
          disabled={ready.length === 0 || confirm.isPending}
          onPress={() => send(ready)}
        />
      ) : null}
      {rows.map((p) => (
        <ProposalRow
          key={p.memberId}
          proposal={p}
          choice={chosen[p.memberId]}
          onChoose={(c) => setChosen((s) => ({ ...s, [p.memberId]: c }))}
          onConfirm={() => {
            const item = itemFor(p);
            if (item) send([item]);
          }}
          busy={confirm.isPending}
        />
      ))}
      {total > size ? (
        <View style={styles.pager}>
          <Button
            testID="link-prev"
            variant="outline"
            label={t('common.previous')}
            disabled={page === 0}
            onPress={() => setPage(page - 1)}
          />
          <Button
            testID="link-next"
            variant="outline"
            label={t('common.next')}
            disabled={(page + 1) * size >= total}
            onPress={() => setPage(page + 1)}
          />
        </View>
      ) : null}
    </AppScreen>
  );
}

function ProposalRow({
  proposal: p,
  choice,
  onChoose,
  onConfirm,
  busy,
}: {
  proposal: Proposal;
  choice: Choice | undefined;
  onChoose: (c: Choice) => void;
  onConfirm: () => void;
  busy: boolean;
}) {
  const { t } = useTranslation();
  const flat = choice ?? (p.proposedFlat ? { flatId: p.proposedFlat.id, label: p.proposedFlat.label } : null);
  const label = p.legacyFlatLabel ?? '';
  return (
    <View style={styles.card} testID={`proposal-${p.memberId}`}>
      <Text style={styles.name}>{p.name}</Text>
      <Text style={styles.muted}>{p.maskedMobile}</Text>
      <Text>{p.roles.map((r) => t(`roles.${r}`)).join(', ')}</Text>
      <Text>
        {p.legacyFlatLabel ? t('linkResidents.notLinked', { label }) : t('linkResidents.noLabel')}
        {!p.proposedFlat && p.matchCount === 0 && p.legacyFlatLabel
          ? ` · ${t('linkResidents.noMatch', { label })}`
          : ''}
        {p.matchCount > 1 ? ` · ${t('linkResidents.manyMatch', { count: p.matchCount, label })}` : ''}
      </Text>
      {p.droppedRoles.length > 0 ? (
        <Text>{t('linkResidents.dropped', { roles: p.droppedRoles.map((r) => t(`roles.${r}`)).join(', ') })}</Text>
      ) : null}
      {flat ? (
        <Text style={styles.name} testID="proposed-flat">
          {flat.label}
        </Text>
      ) : null}
      <FlatPicker
        id={p.memberId}
        label={flat ? t('linkResidents.chooseFlat') : t('linkResidents.searchFlat')}
        onChoose={onChoose}
      />
      <Button
        testID={`confirm-${p.memberId}`}
        label={`${t('linkResidents.confirm')} ${p.name}`}
        disabled={!flat || busy}
        onPress={onConfirm}
      />
    </View>
  );
}

function FlatPicker({ id, label, onChoose }: { id: string; label: string; onChoose: (c: Choice) => void }) {
  const { t } = useTranslation();
  const [text, setText] = useState('');
  const [search, setSearch] = useState('');
  useEffect(() => {
    const timer = setTimeout(() => setSearch(text.trim()), 300);
    return () => clearTimeout(timer);
  }, [text]);
  const results = useFlats(useHspClient(), { search, size: 5 }, search.length >= 1);
  return (
    <View style={styles.picker}>
      <TextField
        testID={`pick-${id}`}
        label={label}
        placeholder={t('linkResidents.flatPlaceholder')}
        value={text}
        onChangeText={setText}
        maxLength={30}
        autoCapitalize="characters"
      />
      {search.length >= 1 && results.data && results.data.items.length === 0 ? (
        <Text style={styles.muted}>{t('linkResidents.noFlatFound')}</Text>
      ) : null}
      {(results.data?.items ?? []).map((f) => (
        <Pressable
          key={f.id}
          testID={`pick-${id}-${f.id}`}
          accessibilityRole="button"
          accessibilityLabel={f.label}
          style={styles.result}
          onPress={() => {
            onChoose({ flatId: f.id, label: f.label });
            setText('');
          }}
        >
          <Text style={styles.name}>{f.label}</Text>
        </Pressable>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 6 },
  picker: { gap: 6 },
  pager: { gap: 8 },
  result: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 10 },
});
