import { FLAT_TYPES, FLAT_USES, useFlats, useMe, useWings, type FlatListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatArea } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const INITIAL = { search: '', wingId: '', type: '', use: '' };

/** S-12: the flats with search and filters (AC-4.4). Occupancy, owners and tenants come with the households (slice B). */
export function FlatsListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const list = useListState(INITIAL, { defaultSort: 'label,asc' });
  const flats = useFlats(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const canEdit = Boolean(me && hasPermission(me.permissions, 'FLATS_EDIT'));
  const noWings = Boolean(wings.data && wings.data.totalItems === 0);

  return (
    <ListScreen<FlatListItem>
      title={t('flats.title')}
      action={
        canEdit ? (
          noWings ? (
            <Button
              testID="flats-to-wings"
              variant="outline"
              label={t('flats.goToWings')}
              onPress={() => router.push('/wings')}
            />
          ) : (
            <Button testID="flat-add" label={t('flats.add')} onPress={() => router.push('/flats/new')} />
          )
        ) : undefined
      }
      filters={
        <>
          <SearchFilter
            label={t('flats.searchLabel')}
            placeholder={t('flats.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-wing"
            label={t('flats.filterWing')}
            allLabel={t('common.all')}
            value={list.filters.wingId}
            options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
            onChange={(v) => list.setFilter('wingId', v)}
          />
          <ChoiceFilter
            testID="filter-type"
            label={t('flats.filterType')}
            allLabel={t('common.all')}
            value={list.filters.type}
            options={FLAT_TYPES.map((x) => ({ value: x, label: t(`structure.flatType.${x}`) }))}
            onChange={(v) => list.setFilter('type', v)}
          />
          <ChoiceFilter
            testID="filter-use"
            label={t('flats.filterUse')}
            allLabel={t('common.all')}
            value={list.filters.use}
            options={FLAT_USES.map((x) => ({ value: x, label: t(`structure.flatUse.${x}`) }))}
            onChange={(v) => list.setFilter('use', v)}
          />
        </>
      }
      sortOptions={[
        { field: 'label', label: t('flats.columns.flat') },
        { field: 'floor', label: t('flats.columns.floor') },
        { field: 'area', label: t('flats.columns.area') },
        { field: 'type', label: t('flats.columns.type') },
      ]}
      sort={list.sort}
      onSort={(field) => list.setSort(list.sort === `${field},asc` ? `${field},desc` : `${field},asc`)}
      renderRow={(f) => (
        <Pressable
          testID={`flat-${f.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('flats.open', { label: f.label })}
          onPress={() => router.push(`/flats/${f.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{f.label}</Text>
            {f.agreementExpired ? <Text style={styles.expired}>{t('flats.agreementExpired')}</Text> : null}
          </View>
          <Text style={styles.muted}>
            {[t(`structure.flatType.${f.type}`), t(`structure.flatUse.${f.use}`), formatArea(f.area)].join(' · ')}
          </Text>
          <Text style={styles.muted}>
            {t('flats.columns.floor')} {f.floor} · {t(`structure.occupancy.${f.occupancy}`)}
          </Text>
        </Pressable>
      )}
      rowKey={(f) => f.id}
      data={flats.data}
      isPending={flats.isPending}
      error={flats.error}
      onRetry={() => void flats.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={noWings ? t('flats.noWings') : t('flats.empty')}
      noMatchText={t('flats.noMatch')}
      loadFailedText={t('flats.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  expired: { color: colors.danger, fontSize: 12, fontWeight: '600' },
});
