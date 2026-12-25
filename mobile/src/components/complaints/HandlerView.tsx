import {
  describeComplaintError,
  downloadComplaintPhoto,
  newRequestKey,
  useHandlerStep,
  type HandlerComplaint,
  type HandlerEntry,
} from '@hsp/shared/api';
import {
  answerTarget,
  assigneeText,
  complaintAbout,
  formatDateTime,
  handlerEntryFacts,
  handlerEntryText,
  solveTarget,
  targetText,
} from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { BackButton, ComplaintDescription, ComplaintHead, Heading, RatingGiven, reopenedRow } from './ComplaintParts';
import { ComplaintPhotosList, type PhotoSource } from './ComplaintPhotosList';
import { ComplaintTimeline, type TimelineLine } from './ComplaintTimeline';
import { CommentBox } from './EntryForm';
import { HandlerEntryBox } from './HandlerEntryBox';
import { HandlerSteps } from './HandlerSteps';
import { RaiserSteps } from './RaiserSteps';

/**
 * S-57 for a handler on the phone (AC-6.5): the names, the assignee, the target times, the internal notes and the whole history. When he raised the
 * complaint himself he also answers as the resident, in a part of its own and through the addresses of the raiser (AC-5.9, design 0.7).
 */
export function HandlerView({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const removal = useHandlerStep(client, c.id);
  const photos: PhotoSource = {
    cacheKey: `handler:${c.id}`,
    load: (photoId) => downloadComplaintPhoto(client, c.id, photoId),
    // AC-11.3: only an own photo, without a reason; the photos of others are taken away on the web
    takeBack:
      c.actions.remove && c.status !== 'CLOSED'
        ? (targetId) => removal.mutate({ step: 'remove', key: newRequestKey(), target: 'PHOTO', targetId })
        : undefined,
  };
  const line = (e: HandlerEntry): TimelineLine => ({
    id: e.id,
    at: e.at,
    by: e.actor?.name ?? t('complaints.by.SYSTEM'),
    what: handlerEntryText(e, t),
    internal: e.kind === 'NOTE',
    facts: handlerEntryFacts(e, t),
    text: e.text,
    textRemovedAt: e.textRemovedAt,
    photos: <ComplaintPhotosList photos={e.photos} of={e.kind === 'NOTE' ? 'ofNote' : 'ofComment'} source={photos} />,
  });
  const { raiser } = c;
  const rows = [
    {
      key: 'raiser',
      label: t('complaints.fields.raisedBy'),
      value: [raiser.name, ...raiser.flats.map((f) => `${f.label} (${t(`households.relation.${f.relation}`)})`)].join(
        '\n',
      ),
    },
    { key: 'raised', label: t('complaints.fields.raisedAt'), value: formatDateTime(c.raisedAt) },
    { key: 'category', label: t('complaints.fields.category'), value: t(`complaintCategory.${c.category}`) },
    { key: 'about', label: t('complaints.fields.about'), value: complaintAbout(c, t) },
    { key: 'assignee', label: t('complaints.fields.assignee'), value: assigneeText(c, t) },
    ...(c.assignedBy && c.assignedAt
      ? [
          {
            key: 'assigned-by',
            label: t('complaints.fields.assigned'),
            value: t('complaints.handler.assignedBy', { name: c.assignedBy.name, time: formatDateTime(c.assignedAt) }),
          },
        ]
      : []),
    { key: 'work', label: t('complaints.fields.workGivenTo'), value: c.workGivenTo || '–' },
    { key: 'answer', label: t('complaints.fields.answerBy'), value: targetText(answerTarget(c), t) },
    { key: 'solve', label: t('complaints.fields.solveBy'), value: targetText(solveTarget(c), t) },
    ...reopenedRow(c.reopenedTimes, t),
  ];
  return (
    <AppScreen>
      <View style={styles.all} testID="handler-view">
        <ComplaintHead complaint={c} />
        {c.isRaiser && c.raiserActions ? (
          <View style={styles.own} testID="own-complaint">
            <Heading text={t('complaints.handler.own')} />
            <Text style={styles.text}>{t('complaints.handler.ownHint')}</Text>
            <RaiserSteps complaint={c} actions={c.raiserActions} />
            <CommentBox id={c.id} allowed={c.raiserActions.comment} />
          </View>
        ) : null}
        <DetailsList rows={rows} />
        {raiser.mark !== 'NONE' ? (
          <Text style={styles.mark} testID="raiser-mark">
            {t(raiser.mark === 'LEFT_FLAT' ? 'complaints.handler.leftFlat' : 'complaints.handler.leftSociety')}
          </Text>
        ) : null}
        <HandlerSteps complaint={c} />
        {removal.isError ? <FormAlert>{describeComplaintError(removal.error, t, c.number)}</FormAlert> : null}
        <ComplaintDescription complaint={c}>
          <ComplaintPhotosList photos={c.photos} of="ofComplaint" source={photos} />
        </ComplaintDescription>
        {c.rating ? <RatingGiven rating={c.rating} /> : null}
        <ComplaintTimeline lines={c.timeline.map(line)} />
        <HandlerEntryBox complaint={c} />
        <BackButton to="/complaints" />
      </View>
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  all: { gap: 16 },
  own: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  text: { fontSize: 14, color: colors.text },
  mark: { fontSize: 14, fontWeight: '600', color: colors.text },
});
