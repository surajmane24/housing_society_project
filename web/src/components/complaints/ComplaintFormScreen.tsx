'use client';

import {
  complaintFieldText,
  describeComplaintError,
  fieldErrorKeys,
  isComplaintAlreadySaved,
  isComplaintsNotLinked,
  newRequestKey,
  useMe,
  useMyFlats,
  useRaiseComplaint,
  type ComplaintInput,
} from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES } from '@hsp/shared/constants';
import {
  checkComplaint,
  COMPLAINT_TEXTS,
  normaliseLineBreaks,
  PHOTO_FILE_LIMITS,
  stripSpaces,
  textLength,
  type ComplaintFormValues,
} from '@hsp/shared/validation';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextAreaField } from '@/components/form/TextAreaField';
import { TextField } from '@/components/form/TextField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { ComplaintsNotLinked } from './ComplaintParts';
import { PhotoUpload, useComplaintPhotos } from './PhotoUpload';

const EMPTY: ComplaintFormValues = { category: '', about: '', flatId: '', place: '', title: '', description: '' };

/** S-56: raise a complaint (US-2, US-3). The form opens when the flats of the person are known. */
export function ComplaintFormScreen() {
  const { t } = useTranslation();
  const flats = useMyFlats(useHspClient());
  if (flats.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!flats.data)
    return (
      <section className="flex flex-col items-start gap-3">
        <FormAlert>{t('complaints.form.flatsFailed')}</FormAlert>
        <Button variant="outline" onClick={() => void flats.refetch()}>
          {t('common.tryAgain')}
        </Button>
      </section>
    );
  if (flats.data.length === 0) return <ComplaintsNotLinked />;
  return <ComplaintForm flats={flats.data.map(({ flatId, label }) => ({ flatId, label }))} />;
}

/** One request key per opened form, kept for every try, so a double press or a lost answer never makes a second complaint (AC-2.6). */
function ComplaintForm({ flats }: { flats: { flatId: string; label: string }[] }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const society = useMe(client).data?.society.name ?? '';
  const raise = useRaiseComplaint(client);
  const [key, setKey] = useState(newRequestKey);
  const [form, setForm] = useState<ComplaintFormValues>(() => ({
    ...EMPTY,
    // with one flat it is already chosen (AC-2.3)
    flatId: flats.length === 1 ? flats[0]!.flatId : '',
  }));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const photos = useComplaintPhotos(PHOTO_FILE_LIMITS);
  // also after success: the next page is on its way
  const locked = raise.isPending || raise.isSuccess;

  const forget = (field: string) =>
    setErrors((e) => Object.fromEntries(Object.entries(e).filter(([name]) => name !== field)));
  const set = (field: keyof ComplaintFormValues, value: string) => {
    setForm((f) => ({ ...f, [field]: value }));
    forget(field);
  };

  const send = async () => {
    const photosReady = photos.confirmSave();
    // what does not belong to "About" is not sent, but stays in the form
    const { value, errors: found } = checkComplaint({
      ...form,
      ...(form.about === 'FLAT' ? { place: '' } : { flatId: '' }),
    });
    setErrors(found);
    setFailure(null);
    if (!value || !photosReady) return;
    try {
      const saved = await raise.mutateAsync({ key, form: { ...value, photoIds: photos.fileIds } as ComplaintInput });
      router.push(`/complaints/${saved.id}`);
    } catch (error) {
      setErrors(fieldErrorKeys(error));
      setFailure(error);
      if (isComplaintAlreadySaved(error)) setKey(newRequestKey());
    }
  };

  const errorAt = (field: string) => (errors[field] ? complaintFieldText(field, errors[field], t) : undefined);
  const label = (field: string) => t(`complaints.fields.${field}`);
  const hasFieldErrors = Object.keys(errors).length > 0;
  if (isComplaintsNotLinked(failure)) return <ComplaintsNotLinked />;

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        if (!locked && !photos.busy) void send();
      }}
    >
      <h1 className="text-2xl font-semibold">{t('complaints.raise')}</h1>
      <div className="flex flex-col gap-2 rounded-md border p-3 text-sm">
        <p data-testid="who-reads">{t('complaints.form.whoReads', { society })}</p>
        <p className="font-medium" data-testid="emergency">
          {t('complaints.form.emergency')}
        </p>
      </div>
      <fieldset disabled={locked} className="contents">
        <Card>
          <CardContent className="flex flex-col gap-4">
            <FormField id="complaint-category" label={label('category')} error={errorAt('category')}>
              {(p) => (
                <NativeSelect {...p} value={form.category} onChange={(e) => set('category', e.target.value)}>
                  <option value="">{t('complaints.form.chooseCategory')}</option>
                  {COMPLAINT_CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {t(`complaintCategory.${c}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <fieldset
              className="flex flex-col gap-2"
              aria-invalid={Boolean(errors.about)}
              aria-describedby={errors.about ? 'complaint-about-error' : undefined}
            >
              <legend className="mb-1.5 text-sm leading-none font-medium">{label('about')}</legend>
              {(['FLAT', 'COMMON_AREA'] as const).map((about) => (
                <label key={about} className="flex items-center gap-2 text-sm">
                  <input
                    type="radio"
                    name="about"
                    className="size-4"
                    value={about}
                    checked={form.about === about}
                    onChange={() => {
                      set('about', about);
                      forget('flatId');
                      forget('place');
                    }}
                  />
                  {t(about === 'FLAT' ? 'complaints.myFlat' : 'complaints.commonArea')}
                </label>
              ))}
              {errors.about && (
                <p id="complaint-about-error" role="alert" className="text-destructive text-sm">
                  {errorAt('about')}
                </p>
              )}
            </fieldset>
            {form.about === 'FLAT' && (
              <FormField id="complaint-flat" label={label('flat')} error={errorAt('flatId')}>
                {(p) => (
                  <NativeSelect {...p} value={form.flatId} onChange={(e) => set('flatId', e.target.value)}>
                    {flats.length > 1 && <option value="">{t('complaints.form.chooseFlat')}</option>}
                    {flats.map((f) => (
                      <option key={f.flatId} value={f.flatId}>
                        {f.label}
                      </option>
                    ))}
                  </NativeSelect>
                )}
              </FormField>
            )}
            {form.about === 'COMMON_AREA' && (
              <TextField
                id="complaint-place"
                label={label('place')}
                hint={t('complaints.form.placeHint')}
                autoComplete="off"
                value={form.place}
                error={errorAt('place')}
                onChange={(e) => set('place', e.target.value)}
              />
            )}
            <TextField
              id="complaint-title"
              label={label('title')}
              autoComplete="off"
              value={form.title}
              error={errorAt('title')}
              onChange={(e) => set('title', e.target.value)}
            />
            <TextAreaField
              id="complaint-description"
              label={label('description')}
              rows={6}
              value={form.description}
              error={errorAt('description')}
              // counted as the server counts it
              hint={t('complaints.form.count', {
                count: textLength(stripSpaces(normaliseLineBreaks(form.description))),
                max: COMPLAINT_TEXTS.description.max.toLocaleString('en-IN'),
              })}
              onChange={(e) => set('description', e.target.value)}
            />
            <PhotoUpload
              photos={photos}
              disabled={locked}
              error={errorAt('photoIds')}
              onChange={() => forget('photoIds')}
            />
          </CardContent>
        </Card>
        {(hasFieldErrors || photos.saveRefused) && <FormAlert>{t('complaints.form.fixErrors')}</FormAlert>}
        {failure !== null && !hasFieldErrors && (
          <FormAlert>
            <span data-testid="complaint-failure">{describeComplaintError(failure, t)}</span>
          </FormAlert>
        )}
      </fieldset>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" disabled={locked || photos.busy}>
          {t('complaints.form.send')}
        </Button>
        <Link href="/my-complaints" className={buttonVariants({ variant: 'outline' })}>
          {t('common.back')}
        </Link>
      </div>
    </form>
  );
}
