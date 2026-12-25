import {
  describeNoticeError,
  downloadNoticeFile,
  isRefused,
  noticeHistoryRows,
  noticeLine,
  useMe,
  useNotice,
  useNoticeReadSummary,
  type NoticeDetails,
  type NoticeManageView,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, isPicture, readLine } from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { StoredFile } from '@/components/files/StoredFile';
import { Button } from '@/components/form/Button';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { NoticeMarks } from './NoticeMarks';
import { NoticeText, NoticeTitle } from './NoticeText';
import { NoticeUnavailable } from './NoticeUnavailable';

/**
 * S-51 on the phone: one notice (F-008 US-9); for a manager also its status, its history and the read line. Opening it is the read receipt.
 * Changing, publishing, pinning, withdrawing, taking a file away and the names of the readers are on the web (Q17).
 */
export function NoticeScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const query = useNotice(client, id);
  const society = useMe(client).data?.society.name ?? '';
  if (query.isPending)
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  // a refusal wins over what was read before: a withdrawn notice leaves the screen
  if (!query.data || isRefused(query.error)) return <NoticeUnavailable error={query.error} />;
  const n = query.data;
  return (
    <AppScreen>
      <NoticeMarks notice={n} />
      <Text style={styles.muted} testID="notice-category">
        {t(`noticeCategory.${n.category}`)}
      </Text>
      <NoticeTitle title={n.title} large />
      <Text style={styles.muted} testID="notice-line">
        {noticeLine(n, society, t)}
      </Text>
      <View style={styles.card}>
        <NoticeText text={n.text} />
      </View>
      {n.files.length > 0 ? (
        <Text style={styles.heading} accessibilityRole="header">
          {t('notices.fields.files')}
        </Text>
      ) : null}
      {n.files.map((file, index) => (
        <StoredFile
          key={file.id}
          ownerId={id}
          file={file}
          number={index + 1}
          alt={t('notices.files.alt', { number: index + 1 })}
          load={() => downloadNoticeFile(client, id, file.id)}
        >
          {isPicture(file.kind) ? null : <Text style={styles.muted}>{t('notices.files.pdfNote')}</Text>}
        </StoredFile>
      ))}
      <Text style={styles.muted}>{t('notices.details.seen')}</Text>
      {n.manage ? <ManagerPart notice={n} manage={n.manage} /> : null}
      <Button variant="link" label={t('notices.back')} onPress={() => router.push('/notices')} />
    </AppScreen>
  );
}

function ManagerPart({ notice, manage }: { notice: NoticeDetails; manage: NoticeManageView }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  // a draft has no read receipts (AC-11.7)
  const seesReads = Boolean(me && hasPermission(me.permissions, 'NOTICE_READS_VIEW')) && manage.state !== 'DRAFT';
  const summary = useNoticeReadSummary(client, notice.id, seesReads);
  return (
    <View style={styles.managers} testID="notice-managers">
      <Text style={styles.heading} accessibilityRole="header">
        {t('notices.details.managers')}
      </Text>
      {seesReads && (summary.data || summary.error) ? (
        <Text style={styles.reads} testID="read-line">
          {summary.data ? readLine(summary.data, t) : describeNoticeError(summary.error, t)}
        </Text>
      ) : null}
      <DetailsList
        rows={[
          { key: 'state', label: t('notices.fields.status'), value: t(`noticeState.${manage.state}`) },
          {
            key: 'showUntil',
            label: t('notices.fields.showUntil'),
            value: manage.showUntil ? formatDateOnly(manage.showUntil) : '–',
          },
          ...noticeHistoryRows(notice, t),
        ]}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16 },
  managers: { gap: 12 },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  reads: { fontSize: 14, fontWeight: '500', color: colors.text },
});
