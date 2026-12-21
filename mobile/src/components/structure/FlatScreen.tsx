import { ApiError, describeError, useDeleteFlat, useFlat, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatArea } from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { HouseholdsSection } from '@/components/households/HouseholdsSection';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-13: one flat with its data. The households and the history are in HouseholdsSection (slice B). */
export function FlatScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const flat = useFlat(client, id);
  const remove = useDeleteFlat(client);
  const [failure, setFailure] = useState<unknown>(null);
  const canEdit = Boolean(me && hasPermission(me.permissions, 'FLATS_EDIT'));
  const canSeeAccount = Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));

  if (flat.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  const f = flat.data;
  if (!f) {
    return (
      <AppScreen>
        <FormAlert>
          {flat.error instanceof ApiError && flat.error.status === 404
            ? t('flats.notFound')
            : describeError(flat.error, t)}
        </FormAlert>
      </AppScreen>
    );
  }
  const yesNo = (b: boolean) => (b ? t('flats.details.yes') : t('flats.details.no'));
  const rows = [
    {
      key: 'wing',
      label: t('flats.details.wing'),
      value: f.wing.name ? `${f.wing.code} – ${f.wing.name}` : f.wing.code,
    },
    { key: 'number', label: t('flats.details.number'), value: f.number },
    { key: 'floor', label: t('flats.details.floor'), value: String(f.floor) },
    { key: 'type', label: t('flats.details.type'), value: t(`structure.flatType.${f.type}`) },
    { key: 'use', label: t('flats.details.use'), value: t(`structure.flatUse.${f.use}`) },
    { key: 'area', label: t('flats.details.area'), value: formatArea(f.area) },
    { key: 'basis', label: t('flats.details.areaBasis'), value: t(`structure.areaBasis.${f.areaBasis}`) },
    {
      key: 'share',
      label: t('flats.details.shareCertificateNo'),
      value: f.shareCertificateNo ?? t('structure.notGiven'),
    },
    { key: 'owner', label: t('flats.details.ownerLivesHere'), value: yesNo(f.ownerLivesHere) },
    { key: 'occupancy', label: t('flats.details.occupancy'), value: t(`structure.occupancy.${f.occupancy}`) },
  ];
  const ask = () =>
    confirmAction({
      title: t('flats.deleteTitle', { label: f.label }),
      text: t('flats.deleteText'),
      confirmLabel: t('flats.deleteConfirm'),
      cancelLabel: t('common.cancel'),
      onConfirm: () => {
        setFailure(null);
        remove.mutateAsync({ id: f.id, version: f.version }).then(() => router.replace('/flats'), setFailure);
      },
    });

  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header" testID="flat-label">
        {t('flats.details.title', { label: f.label })}
      </Text>
      <DetailsList rows={rows} />
      <HouseholdsSection flat={f} canManage={Boolean(me && hasPermission(me.permissions, 'RESIDENTS_MANAGE'))} />
      {failure !== null ? (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'FLAT_HAS_HISTORY'
            ? t('flats.deleteHasHistory')
            : describeError(failure, t)}
        </FormAlert>
      ) : null}
      {canEdit ? (
        <Button
          testID="flat-edit"
          variant="outline"
          label={t('flats.details.edit')}
          onPress={() => router.push(`/flats/${f.id}/edit`)}
        />
      ) : null}
      {canEdit ? (
        <Button testID="flat-delete" variant="outline" label={t('flats.details.delete')} onPress={ask} />
      ) : null}
      {canSeeAccount ? (
        <Button
          testID="flat-account"
          variant="outline"
          label={t('flats.details.account')}
          onPress={() => router.push(`/dues/${f.id}`)}
        />
      ) : null}
      <Button
        testID="flat-back"
        variant="outline"
        label={t('flats.details.back')}
        onPress={() => router.replace('/flats')}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
