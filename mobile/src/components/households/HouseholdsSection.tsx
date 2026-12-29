import {
  ApiError,
  describeError,
  useEndLink,
  useFlatHistory,
  useMakePrimary,
  useRemoveLink,
  type FlatDetails,
  type LinkView,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatDate, formatDateOnly, formatMovedIn } from '@hsp/shared/format';
import { endSchema } from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { AccessLossSummary } from '@/components/households/AccessLossSummary';
import { DateField } from '@/components/households/DateField';
import { useSimpleForm } from '@/components/households/useSimpleForm';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-13 on the phone: the owner household, the tenant household with the agreement, and the past residents of a flat. The buttons
 * need RESIDENTS_MANAGE. Correcting dates and editing the agreement are done on the web (design 6.2).
 */
export function HouseholdsSection({ flat, canManage }: { flat: FlatDetails; canManage: boolean }) {
  const { t } = useTranslation();
  const router = useRouter();
  const [ending, setEnding] = useState<LinkView | null>(null);
  const go = (path: string, label: string, testID: string) => (
    <Button
      key={testID}
      testID={testID}
      variant="outline"
      label={label}
      onPress={() => router.push(`/flats/${flat.id}${path}`)}
    />
  );
  const tenancy = flat.tenantHousehold;
  const owners = flat.ownerHousehold.members;
  return (
    <View style={styles.section}>
      <Household
        title={t('households.owners')}
        testID="owner-household"
        members={owners}
        empty={t('households.noOwner')}
        canManage={canManage}
        onEnd={setEnding}
        flatId={flat.id}
      >
        {canManage ? (
          <>
            {go('/owners/new', t('households.actions.addOwner'), 'add-owner')}
            {owners.length > 0 ? go('/transfer', t('households.actions.transfer'), 'transfer') : null}
            {owners.length > 0 ? go('/family/new', t('households.actions.addFamily'), 'add-family-owner') : null}
          </>
        ) : null}
      </Household>
      <Household
        title={t('households.tenants')}
        testID="tenant-household"
        members={tenancy?.members ?? []}
        empty={t('households.noTenancy')}
        canManage={canManage}
        onEnd={setEnding}
        flatId={flat.id}
      >
        {tenancy ? (
          <View testID="tenancy-facts" style={styles.facts}>
            <Text>
              {tenancy.agreementStart && tenancy.agreementEnd
                ? t('households.tenancy.agreementPeriod', {
                    from: formatDateOnly(tenancy.agreementStart),
                    to: formatDateOnly(tenancy.agreementEnd),
                  })
                : t('households.tenancy.agreementNone')}
              {tenancy.agreementExpired ? ` · ${t('flats.agreementExpired')}` : ''}
            </Text>
            <Text>
              {t(`households.police.${tenancy.policeVerification}`)}
              {tenancy.policeVerifiedOn
                ? ` · ${t('households.tenancy.verifiedOn', { date: formatDateOnly(tenancy.policeVerifiedOn) })}`
                : ''}
            </Text>
          </View>
        ) : null}
        {canManage ? (
          <>
            {!tenancy ? go('/tenancy/new', t('households.actions.startTenancy'), 'start-tenancy') : null}
            {tenancy ? go('/tenancy/tenants/new', t('households.actions.addCoTenant'), 'add-cotenant') : null}
            {tenancy ? go('/move-out', t('households.actions.moveOut'), 'move-out') : null}
            {tenancy ? go('/family/new', t('households.actions.addFamily'), 'add-family-tenant') : null}
          </>
        ) : null}
      </Household>
      {ending ? <EndPanel flat={flat} link={ending} onDone={() => setEnding(null)} /> : null}
      <History flat={flat} />
    </View>
  );
}

function Household({
  title,
  testID,
  members,
  empty,
  canManage,
  onEnd,
  flatId,
  children,
}: {
  title: string;
  testID: string;
  members: LinkView[];
  empty: string;
  canManage: boolean;
  onEnd: (l: LinkView) => void;
  flatId: string;
  children: ReactNode;
}) {
  return (
    <View style={styles.card} testID={testID}>
      <Text style={styles.heading}>{title}</Text>
      {children}
      {members.length === 0 ? <Text style={styles.muted}>{empty}</Text> : null}
      {members.map((m) => (
        <MemberRow key={m.linkId} flatId={flatId} link={m} canManage={canManage} onEnd={onEnd} />
      ))}
    </View>
  );
}

function MemberRow({
  flatId,
  link,
  canManage,
  onEnd,
}: {
  flatId: string;
  link: LinkView;
  canManage: boolean;
  onEnd: (l: LinkView) => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const primary = useMakePrimary(client, flatId);
  const remove = useRemoveLink(client, flatId);
  const router = useRouter();
  const [failure, setFailure] = useState<unknown>(null);
  const run = (action: Promise<unknown>) => {
    setFailure(null);
    action.then(undefined, setFailure);
  };
  return (
    <View style={styles.member} testID={`member-${link.linkId}`}>
      <Text style={styles.name} onPress={() => router.push(`/people/${link.memberId}`)}>
        {link.name}
        {link.primary ? ` · ${t('households.primary')}` : ''}
      </Text>
      <Text>
        {link.relation === 'FAMILY' && link.familyRelation
          ? t(`households.familyRelation.${link.familyRelation}`)
          : t(`households.relation.${link.relation}`)}
      </Text>
      <Text style={styles.muted}>{link.mobile ?? link.maskedMobile}</Text>
      <Text style={styles.muted}>{formatMovedIn(link, t('households.before'))}</Text>
      {link.addedByName ? (
        <Text style={styles.muted} testID={`added-by-${link.linkId}`}>
          {t('households.addedBy', { name: link.addedByName, date: formatDate(link.addedOn) })}
        </Text>
      ) : null}
      {canManage ? (
        <>
          <Button
            testID={`end-${link.linkId}`}
            variant="outline"
            label={`${t('households.actions.end')} ${link.name}`}
            onPress={() => onEnd(link)}
          />
          {!link.primary && link.relation !== 'FAMILY' ? (
            <Button
              testID={`primary-${link.linkId}`}
              variant="outline"
              label={`${t('households.actions.makePrimary')} ${link.name}`}
              disabled={primary.isPending}
              onPress={() => run(primary.mutateAsync({ linkId: link.linkId, version: link.version }))}
            />
          ) : null}
          <Button
            testID={`mistake-${link.linkId}`}
            variant="outline"
            label={`${t('households.actions.removeByMistake')} ${link.name}`}
            onPress={() =>
              confirmAction({
                title: t('households.removeTitle', { name: link.name, label: '' }).trim(),
                text: t('households.removeText'),
                confirmLabel: t('households.removeConfirm'),
                cancelLabel: t('common.cancel'),
                onConfirm: () => run(remove.mutateAsync({ linkId: link.linkId, version: link.version })),
              })
            }
          />
        </>
      ) : null}
      {failure !== null ? <FormAlert>{describeError(failure, t)}</FormAlert> : null}
    </View>
  );
}

function EndPanel({ flat, link, onDone }: { flat: FlatDetails; link: LinkView; onDone: () => void }) {
  const { t } = useTranslation();
  const end = useEndLink(useHspClient(), flat.id);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useSimpleForm(endSchema(), { date: '' });
  const submit = async () => {
    const v = form.validate();
    if (!v) return;
    setFailure(null);
    try {
      await end.mutateAsync({ linkId: link.linkId, date: v.date, version: link.version });
      onDone();
    } catch (error) {
      setFailure(describeError(error, t));
    }
  };
  return (
    <View style={styles.card} testID="end-panel">
      <Text style={styles.heading}>{t('households.form.endTitle', { name: link.name })}</Text>
      <DateField
        testID="end-date"
        label={t('households.form.endDate')}
        value={form.values.date}
        onChange={(v) => form.set('date', v)}
        error={form.errors.date ? t(form.errors.date) : undefined}
      />
      <AccessLossSummary flatId={flat.id} input={{ scope: 'LINK', linkId: link.linkId }} />
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button testID="end-confirm" label={t('households.form.confirm')} onPress={() => void submit()} />
      <Button testID="end-cancel" variant="outline" label={t('households.form.cancel')} onPress={onDone} />
    </View>
  );
}

function History({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const history = useFlatHistory(useHspClient(), flat.id, page, flat.hasHistory);
  if (!flat.hasHistory) return null;
  const items = history.data?.items ?? [];
  const total = history.data?.totalItems ?? 0;
  const size = history.data?.size ?? 10;
  return (
    <View style={styles.card} testID="flat-history">
      <Text style={styles.heading}>{t('households.history')}</Text>
      {history.isPending ? <Text style={styles.muted}>{t('common.loading')}</Text> : null}
      {history.error instanceof ApiError ? (
        <FormAlert>{describeFailedRead(history.error, t, t('households.loadHistoryFailed'))}</FormAlert>
      ) : null}
      {history.data && items.length === 0 ? <Text style={styles.muted}>{t('households.noHistory')}</Text> : null}
      {items.map((l) => (
        <View key={l.linkId} style={styles.member}>
          <Text style={styles.name}>{l.name}</Text>
          <Text>{t(`households.relation.${l.relation}`)}</Text>
          <Text style={styles.muted}>
            {formatMovedIn(l, t('households.before'))} → {l.movedOutOn ? formatDateOnly(l.movedOutOn) : ''}
          </Text>
          {l.endReason ? <Text style={styles.muted}>{t(`households.endReason.${l.endReason}`)}</Text> : null}
        </View>
      ))}
      {total > size ? (
        <View style={styles.pager}>
          <Button
            testID="history-prev"
            variant="outline"
            label={t('common.previous')}
            disabled={page === 0}
            onPress={() => setPage(page - 1)}
          />
          <Button
            testID="history-next"
            variant="outline"
            label={t('common.next')}
            disabled={(page + 1) * size >= total}
            onPress={() => setPage(page + 1)}
          />
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: 12 },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 8 },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  member: { gap: 2, paddingVertical: 6, borderTopWidth: 1, borderTopColor: colors.border },
  facts: { gap: 2 },
  pager: { gap: 8 },
});
