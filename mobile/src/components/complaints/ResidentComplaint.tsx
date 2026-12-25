import {
  describeComplaintError,
  downloadMyComplaintPhoto,
  isRefused,
  newRequestKey,
  useMyComplaint,
  useRemoveMyComplaintPhoto,
  type ResidentComplaint as Complaint,
  type ResidentEntry,
} from '@hsp/shared/api';
import { complaintAbout, formatDateTime, residentEntryBy } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { View, StyleSheet } from 'react-native';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import {
  BackButton,
  ComplaintDescription,
  ComplaintGone,
  ComplaintHead,
  ComplaintLoading,
  ComplaintNotLoaded,
  RatingGiven,
  reopenedRow,
} from './ComplaintParts';
import { ComplaintPhotosList, type PhotoSource } from './ComplaintPhotosList';
import { ComplaintTimeline, type TimelineLine } from './ComplaintTimeline';
import { CommentBox } from './EntryForm';
import { RaiserSteps } from './RaiserSteps';

/** Loads the own complaint through the address of the raiser. Everything below takes only the resident type, so nothing internal can reach it (AC-4.4). */
export function ResidentComplaint({
  id,
  backTo = '/my-complaints',
}: {
  id: string;
  backTo?: '/my-complaints' | '/complaints';
}) {
  const query = useMyComplaint(useHspClient(), id);
  if (query.isPending) return <ComplaintLoading />;
  // a refusal wins over what was read before: after a move-out the complaint leaves the screen (AC-5.5)
  if (isRefused(query.error)) return <ComplaintGone backTo={backTo} />;
  if (!query.data) return <ComplaintNotLoaded error={query.error} onRetry={() => void query.refetch()} />;
  return <ResidentView complaint={query.data} />;
}

function ResidentView({ complaint: c }: { complaint: Complaint }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const remove = useRemoveMyComplaintPhoto(client, c.id);
  const photos: PhotoSource = {
    cacheKey: `mine:${c.id}`,
    load: (photoId) => downloadMyComplaintPhoto(client, c.id, photoId),
    takeBack: c.status === 'CLOSED' ? undefined : (photoId) => remove.mutate({ photoId, key: newRequestKey() }),
  };
  const line = (e: ResidentEntry): TimelineLine => ({
    id: e.id,
    at: e.at,
    by: residentEntryBy(e, t),
    what: t(`complaints.history.${e.kind}`),
    text: e.text,
    textRemovedAt: e.textRemovedAt,
    photos: <ComplaintPhotosList photos={e.photos} of="ofComment" source={photos} />,
  });
  return (
    <AppScreen>
      <View style={styles.all} testID="resident-view">
        <ComplaintHead complaint={c} />
        <RaiserSteps complaint={c} actions={c.actions} />
        <DetailsList
          rows={[
            { key: 'category', label: t('complaints.fields.category'), value: t(`complaintCategory.${c.category}`) },
            { key: 'about', label: t('complaints.fields.about'), value: complaintAbout(c, t) },
            { key: 'raised', label: t('complaints.fields.raisedAt'), value: formatDateTime(c.raisedAt) },
            { key: 'last', label: t('complaints.fields.lastAt'), value: formatDateTime(c.lastUpdateAt) },
            ...reopenedRow(c.reopenedTimes, t),
          ]}
        />
        {remove.isError ? <FormAlert>{describeComplaintError(remove.error, t, c.number)}</FormAlert> : null}
        <ComplaintDescription complaint={c}>
          <ComplaintPhotosList photos={c.photos} of="ofComplaint" source={photos} />
        </ComplaintDescription>
        {c.rating ? <RatingGiven rating={c.rating} /> : null}
        <ComplaintTimeline lines={c.timeline.map(line)} />
        <CommentBox id={c.id} allowed={c.actions.comment} />
        <BackButton to="/my-complaints" />
      </View>
    </AppScreen>
  );
}

const styles = StyleSheet.create({ all: { gap: 16 } });
