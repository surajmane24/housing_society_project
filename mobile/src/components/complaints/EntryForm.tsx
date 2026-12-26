import { complaintTextError, describeComplaintError, useComplaintEntry, useRaiserStep } from '@hsp/shared/api';
import { COMMENT_PHOTO_LIMITS } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View, StyleSheet } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { useHspClient } from '@/providers';
import { Heading } from './ComplaintParts';
import { PhotoUpload, useComplaintPhotos } from './PhotoUpload';

/**
 * A text with up to two photos under a complaint: the comment of the raiser and, with a choice above it, the note or the reply of a handler. After a
 * refusal text and photos stay, also when the complaint was closed meanwhile (`closed`). The parent makes a new form (`key`) after it was sent.
 */
export function EntryForm({
  testID,
  title,
  children,
  label,
  hint,
  button,
  closed,
  onSend,
}: {
  testID: string;
  title: string;
  /** Above the text: who will read it. */
  children?: ReactNode;
  label: string;
  hint: string;
  button: string;
  /** The text cannot be sent now; it stays readable. A form in which nothing was done is not shown then. */
  closed: boolean;
  onSend: (entry: { key: string; text: string; photoIds: string[] }) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const photos = useComplaintPhotos(COMMENT_PHOTO_LIMITS);
  const { text, textKey, photosKey, failure, busy, ...entry } = useComplaintEntry(photos, onSend);
  if (closed && !children && text === '' && photos.items.length === 0) return null;
  return (
    <>
      <Heading text={title} />
      {children}
      <TextField
        testID={`${testID}-text`}
        label={label}
        hint={hint}
        multiline
        editable={!busy}
        value={text}
        error={textKey ? complaintTextError('comment', textKey, t) : undefined}
        onChangeText={entry.setText}
      />
      <PhotoUpload
        testID={`${testID}-photos`}
        photos={photos}
        disabled={busy}
        error={photosKey ? t(photosKey, { defaultValue: t('validation.invalid') }) : undefined}
      />
      {closed ? <FormAlert>{t('errors.COMPLAINT_CLOSED')}</FormAlert> : null}
      {failure !== null && !closed ? <FormAlert>{describeComplaintError(failure, t)}</FormAlert> : null}
      <Button
        testID={`${testID}-send`}
        label={button}
        disabled={busy || photos.busy || closed}
        onPress={() => void entry.send()}
      />
    </>
  );
}

/** Where the raiser writes to the committee (US-10), while the server lets him comment. */
export function CommentBox({ id, allowed }: { id: string; allowed: boolean }) {
  const { t } = useTranslation();
  const step = useRaiserStep(useHspClient(), id);
  const [sent, setSent] = useState(0);
  return (
    <View style={styles.box}>
      <EntryForm
        key={sent}
        testID="comment"
        title={t('complaints.comment.title')}
        label={t('complaints.comment.text')}
        hint={t('complaints.comment.hint')}
        button={t('complaints.comment.send')}
        closed={!allowed}
        onSend={async (entry) => {
          await step.mutateAsync({ step: 'comment', ...entry });
          setSent((n) => n + 1);
        }}
      />
      {sent > 0 ? <FormAlert tone="info">{t('complaints.comment.sent')}</FormAlert> : null}
    </View>
  );
}

const styles = StyleSheet.create({ box: { gap: 12 } });
