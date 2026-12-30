import { PERSON_STATUSES, ROLES, useEmailSummary, useMe, usePeople, type PersonListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDate, residenceText } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const INITIAL = { search: '', role: '', status: '', linked: '', emailState: '' };

/** S-5: the people of the society with search, filters, sorting and paging (AC-6.1). Somebody without PEOPLE_VIEW sees "no access" (AC-3.2). */
export function PeopleScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const list = useListState(INITIAL, { defaultSort: 'name,asc' });
  const people = usePeople(client, list.query, me ? hasPermission(me.permissions, 'PEOPLE_VIEW') : false);
  const mayHelp = Boolean(me && hasPermission(me.permissions, 'PEOPLE_LOGIN_EMAIL'));
  const cannotLogIn = useEmailSummary(client, mayHelp).data?.cannotLogIn ?? 0;
  if (!me) return null;
  if (!hasPermission(me.permissions, 'PEOPLE_VIEW')) {
    return (
      <AppScreen>
        <Text style={styles.title} testID="forbidden">
          {t('forbidden.title')}
        </Text>
        <Text style={styles.muted}>{t('forbidden.text')}</Text>
      </AppScreen>
    );
  }
  return (
    <ListScreen<PersonListItem>
      title={t('people.title')}
      action={
        hasPermission(me.permissions, 'PEOPLE_INVITE') ? (
          <Button testID="invite-person" label={t('people.invite')} onPress={() => router.push('/people/invite')} />
        ) : undefined
      }
      filters={
        <>
          {cannotLogIn > 0 ? (
            <View style={styles.banner} testID="cannot-log-in">
              <FormAlert>{t('loginEmail.cannotLogIn', { count: cannotLogIn })}</FormAlert>
              <Button
                testID="show-missing-email"
                variant="link"
                label={t('loginEmail.showThem')}
                onPress={() => list.setFilter('emailState', 'MISSING')}
              />
            </View>
          ) : null}
          <SearchFilter
            label={t('people.searchLabel')}
            placeholder={t('people.searchPlaceholder')}
            value={list.filters.search}
            onChange={(text) => list.setFilter('search', text)}
          />
          <ChoiceFilter
            testID="filter-role"
            label={t('people.roleFilter')}
            allLabel={t('common.all')}
            value={list.filters.role}
            options={ROLES.map((r) => ({ value: r, label: t(`roles.${r}`) }))}
            onChange={(v) => list.setFilter('role', v)}
          />
          <ChoiceFilter
            testID="filter-linked"
            label={t('people.linkedFilter')}
            allLabel={t('common.all')}
            value={list.filters.linked}
            options={[
              { value: 'true', label: t('people.linkedYes') },
              { value: 'false', label: t('people.linkedNo') },
            ]}
            onChange={(v) => list.setFilter('linked', v)}
          />
          <ChoiceFilter
            testID="filter-status"
            label={t('people.statusFilter')}
            allLabel={t('common.all')}
            value={list.filters.status}
            options={PERSON_STATUSES.map((s) => ({ value: s, label: t(`member.status.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <ChoiceFilter
            testID="filter-email"
            label={t('loginEmail.filter')}
            allLabel={t('common.all')}
            value={list.filters.emailState}
            options={[{ value: 'MISSING', label: t('loginEmail.filterMissing') }]}
            onChange={(v) => list.setFilter('emailState', v)}
          />
        </>
      }
      sortOptions={[
        { field: 'name', label: t('people.columns.name') },
        { field: 'invitedAt', label: t('people.columns.invited') },
      ]}
      sort={list.sort}
      onSort={(field) => list.setSort(list.sort === `${field},asc` ? `${field},desc` : `${field},asc`)}
      renderRow={(p) => (
        <Pressable
          testID={`person-${p.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('people.open', { name: p.name })}
          onPress={() => router.push(`/people/${p.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{p.name}</Text>
            <PersonStatusBadge status={p.status} />
          </View>
          <Text style={styles.muted}>{p.maskedMobile}</Text>
          <Text style={styles.muted}>
            {[residenceText(p, t), p.roles.map((r) => t(`roles.${r}`)).join(', ')].filter(Boolean).join(' · ')}
          </Text>
          <Text
            testID={`person-email-${p.id}`}
            style={[styles.muted, p.emailState === 'MISSING' ? styles.missing : null]}
          >{`${t('loginEmail.column')}: ${t(`loginEmail.state.${p.emailState}`)}`}</Text>
          <Text style={styles.muted}>
            {formatDate(p.invitedAt)}
            {p.invitedByName ? ` · ${t('people.invitedBy', { name: p.invitedByName })}` : ''}
          </Text>
        </Pressable>
      )}
      rowKey={(p) => p.id}
      data={people.data}
      isPending={people.isPending}
      error={people.error}
      onRetry={() => void people.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('people.empty')}
      noMatchText={t('people.noMatch')}
      loadFailedText={t('people.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  missing: { color: colors.danger, fontWeight: '600' },
  banner: { gap: 4 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  // a long name wraps inside the row and never pushes the status badge off the screen (BUG-6)
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
});
