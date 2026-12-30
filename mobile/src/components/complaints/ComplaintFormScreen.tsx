import {
  complaintFieldText,
  describeComplaintError,
  isComplaintsNotLinked,
  useComplaintForm,
  useMe,
  useMyFlats,
  describeFailedRead,
} from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import {
  COMPLAINT_TEXTS,
  normaliseLineBreaks,
  PHOTO_FILE_LIMITS,
  stripSpaces,
  textLength,
} from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { ComplaintLoading, ComplaintsNotLinked } from './ComplaintParts';
import { PhotoUpload, useComplaintPhotos } from './PhotoUpload';

/** S-56 on the phone: raise a complaint with the camera or the gallery (US-2, US-3). The form opens when the flats of the person are known. */
export function ComplaintFormScreen() {
  const { t } = useTranslation();
  const flats = useMyFlats(useHspClient());
  if (flats.isPending) return <ComplaintLoading />;
  if (!flats.data)
    return (
      <AppScreen>
        <FormAlert>{describeFailedRead(flats.error, t, t('complaints.form.flatsFailed'))}</FormAlert>
        <Button variant="outline" label={t('common.tryAgain')} onPress={() => void flats.refetch()} />
      </AppScreen>
    );
  if (flats.data.length === 0) return <ComplaintsNotLinked />;
  return <ComplaintForm flats={flats.data.map(({ flatId, label }) => ({ flatId, label }))} />;
}

function ComplaintForm({ flats }: { flats: { flatId: string; label: string }[] }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const society = useMe(client).data?.society.name ?? '';
  const photos = useComplaintPhotos(PHOTO_FILE_LIMITS);
  const { form, set, errors, forget, failure, locked, send } = useComplaintForm(client, flats, photos, ({ id }) =>
    // the form is left for good: "Back" on the complaint does not open it again
    router.replace(`/complaints/${id}`),
  );
  const errorAt = (field: string) => (errors[field] ? complaintFieldText(field, errors[field], t) : undefined);
  const label = (field: string) => t(`complaints.fields.${field}`);
  const choose = { changeLabel: t('common.change') };
  const hasFieldErrors = Object.keys(errors).length > 0;
  if (isComplaintsNotLinked(failure)) return <ComplaintsNotLinked />;

  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('complaints.raise')}
      </Text>
      <View style={styles.card}>
        <Text style={styles.text} testID="who-reads">
          {t('complaints.form.whoReads', { society })}
        </Text>
        <Text style={styles.strong} testID="emergency">
          {t('complaints.form.emergency')}
        </Text>
      </View>
      <ChoiceField
        {...choose}
        testID="category"
        label={label('category')}
        chooseLabel={t('complaints.form.chooseCategory')}
        // eleven long names: the chosen one is shown, the others open with "Change"
        collapseAfter={5}
        options={COMPLAINT_CATEGORIES.map((c) => ({ value: c, label: t(`complaintCategory.${c}`) }))}
        value={form.category}
        error={errorAt('category')}
        onChange={(v) => set('category', v)}
      />
      <ChoiceField
        {...choose}
        testID="about"
        label={label('about')}
        chooseLabel=""
        options={[
          { value: 'FLAT', label: t('complaints.myFlat') },
          { value: 'COMMON_AREA', label: t('complaints.commonArea') },
        ]}
        value={form.about}
        error={errorAt('about')}
        onChange={(v) => set('about', v)}
      />
      {form.about === 'FLAT' ? (
        <ChoiceField
          {...choose}
          testID="flat"
          label={label('flat')}
          chooseLabel={t('complaints.form.chooseFlat')}
          options={flats.map((f) => ({ value: f.flatId, label: f.label }))}
          value={form.flatId}
          error={errorAt('flatId')}
          onChange={(v) => set('flatId', v)}
        />
      ) : null}
      {form.about === 'COMMON_AREA' ? (
        <TextField
          testID="place"
          label={label('place')}
          hint={t('complaints.form.placeHint')}
          value={form.place}
          error={errorAt('place')}
          onChangeText={(v) => set('place', v)}
        />
      ) : null}
      <TextField
        testID="title"
        label={label('title')}
        value={form.title}
        error={errorAt('title')}
        onChangeText={(v) => set('title', v)}
      />
      <TextField
        testID="description"
        label={label('description')}
        multiline
        value={form.description}
        error={errorAt('description')}
        // counted as the server counts it
        hint={t('complaints.form.count', {
          count: textLength(stripSpaces(normaliseLineBreaks(form.description))),
          max: COMPLAINT_TEXTS.description.max.toLocaleString('en-IN'),
        })}
        onChangeText={(v) => set('description', v)}
      />
      <PhotoUpload photos={photos} disabled={locked} error={errorAt('photoIds')} onChange={() => forget('photoIds')} />
      {hasFieldErrors || photos.saveRefused ? <FormAlert>{t('complaints.form.fixErrors')}</FormAlert> : null}
      {failure !== null && !hasFieldErrors ? <FormAlert>{describeComplaintError(failure, t)}</FormAlert> : null}
      <Button
        testID="send"
        label={t('complaints.form.send')}
        disabled={locked || photos.busy}
        onPress={() => void send()}
      />
      <Button
        testID="back"
        variant="outline"
        label={t('common.back')}
        onPress={() => router.replace('/my-complaints')}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 8 },
  text: { fontSize: 14, color: colors.text },
  strong: { fontSize: 14, fontWeight: '600', color: colors.text },
});
