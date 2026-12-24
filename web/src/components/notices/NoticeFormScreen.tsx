'use client';

import {
  ApiError,
  describeNoticeError,
  discardNoticeFile,
  fieldErrorKeys,
  isRefused,
  newRequestKey,
  noticeFieldText,
  uploadNoticeFile,
  useNotice,
  useNoticeAction,
  useSaveNotice,
  type NoticeChangeInput,
  type NoticeDetails,
  type NoticeManageView,
} from '@hsp/shared/api';
import { NOTICE_CATEGORIES } from '@hsp/shared/constants';
import { todayIst } from '@hsp/shared/format';
import {
  acceptOf,
  checkNotice,
  normaliseLineBreaks,
  NOTICE_FILE_LIMITS,
  NOTICE_LIMITS,
  noticeDayLimits,
  stripSpaces,
  textLength,
  type NoticeFormValues,
} from '@hsp/shared/validation';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FileUploadList } from '@/components/files/FileUploadList';
import { useFileUploads } from '@/components/files/useFileUploads';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextAreaField } from '@/components/form/TextAreaField';
import { TextField } from '@/components/form/TextField';
import { TickField } from '@/components/form/TickField';
import { DateField } from '@/components/households/DateField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { NoticeUnavailable } from './NoticeUnavailable';
import { usePublishQuestion } from './usePublishQuestion';

/** S-53: write a notice, or change the one with this `id` (F-008 US-2, US-3, US-4, US-6). */
export function NoticeFormScreen({ id }: { id?: string }) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t(id ? 'notices.change' : 'notices.new')}</h1>
      {id ? <ChangeNotice id={id} /> : <NoticeForm />}
    </section>
  );
}

type Managed = NoticeDetails & { manage: NoticeManageView };

/** Waits for the present state of the notice, never one from the cache, and keeps it: what the person sees is what he changes (AC-2.5). */
function ChangeNotice({ id }: { id: string }) {
  const { t } = useTranslation();
  const query = useNotice(useHspClient(), id);
  const [opened, setOpened] = useState<Managed | null>(null);
  if (!opened && query.data?.manage && query.isFetchedAfterMount && !query.isFetching && !query.isError)
    setOpened({ ...query.data, manage: query.data.manage });

  if (opened?.manage.actions.change) return <NoticeForm notice={opened} />;
  if (opened)
    return (
      <div className="flex flex-col items-start gap-3">
        <FormAlert>{t('errors.NOTICE_WITHDRAWN')}</FormAlert>
        <Link href={`/notices/${id}`} className={buttonVariants({ variant: 'outline' })}>
          {t('common.back')}
        </Link>
      </div>
    );
  if (query.isError && (!query.data || isRefused(query.error))) return <NoticeUnavailable error={query.error} />;
  return <p className="text-muted-foreground">{t('common.loading')}</p>;
}

const valuesOf = (n: Managed | undefined): NoticeFormValues => ({
  title: n?.title ?? '',
  category: n?.category ?? '',
  text: n?.text ?? '',
  showUntil: n?.manage.showUntil ?? '',
});

const sameValues = (a: NoticeFormValues, b: NoticeFormValues) =>
  a.title === b.title && a.category === b.category && a.text === b.text && a.showUntil === b.showUntil;

const sameFiles = (a: string[], b: string[]) => a.length === b.length && a.every((id) => b.includes(id));

/** What went wrong, and how far a press on "Publish" got before it: a draft is saved, published and pinned in steps. */
interface Failure {
  error: unknown;
  after: 'nothing' | 'saved' | 'published';
}

/**
 * One request key per opened form, kept for every try, so a lost answer or a double click never makes a second notice (AC-2.7, 4.4). After a refusal
 * the values and the files stay.
 */
function NoticeForm({ notice }: { notice?: Managed }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const save = useSaveNotice(client);
  const act = useNoticeAction(client);
  const [key] = useState(() => newRequestKey());
  /** What the server has: moves on when a draft was saved but could not be published. */
  const [saved, setSaved] = useState(() => ({
    version: notice?.manage.version ?? 0,
    values: valuesOf(notice),
    fileIds: (notice?.files ?? []).map((f) => f.id),
  }));
  const [form, setForm] = useState(saved.values);
  const [urgent, setUrgent] = useState(false);
  const [pinned, setPinned] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<Failure | null>(null);
  // "done": the next page is on its way, or the notice is published and this form is over
  const [step, setStep] = useState<'open' | 'busy' | 'done'>('open');
  const files = useFileUploads({
    limits: NOTICE_FILE_LIMITS,
    initial: notice?.files ?? [],
    upload: (file) => uploadNoticeFile(client, file),
    discard: (fileId) => discardNoticeFile(client, fileId),
  });
  const today = todayIst();
  const isDraft = !notice || notice.manage.state === 'DRAFT';

  const forget = (field: string) =>
    setErrors((e) => Object.fromEntries(Object.entries(e).filter(([name]) => name !== field)));
  const set = (field: keyof NoticeFormValues, value: string) => {
    setForm((f) => ({ ...f, [field]: value }));
    forget(field);
  };

  const publishNow = (asUrgent: boolean) => void send(true, asUrgent);
  const question = usePublishQuestion(publishNow);
  const locked = step !== 'open' || question.isAsking;

  /** The values to send, or null with an error at every wrong field and at every file that was not uploaded (AC-3.8). A day that nobody touched is checked only when the notice is published (R-9). */
  const checked = (publish: boolean) => {
    const filesReady = files.confirmSave();
    const { value, errors: found } = checkNotice(form, today, publish ? '' : saved.values.showUntil);
    setErrors(found ?? {});
    setFailure(null);
    question.forgetProblem();
    return filesReady ? value : null;
  };

  const send = async (publish: boolean, asUrgent = false) => {
    const value = checked(publish);
    if (!value) return;
    const { showUntil, ...rest } = value;
    // the schema has checked the category
    const body = { ...rest, ...(showUntil ? { showUntil } : {}), fileIds: files.fileIds } as Omit<
      NoticeChangeInput,
      'version'
    >;
    let after: Failure['after'] = 'nothing';
    setStep('busy');
    try {
      let id: string;
      if (!notice) {
        // one step on the server: with a refusal nothing is saved, published or sent
        id = (await save.mutateAsync({ key, form: { ...body, publish, urgent: asUrgent, pinned: publish && pinned } }))
          .id;
      } else {
        id = notice.id;
        let version = saved.version;
        // publishing a draft that nobody touched does not count as a change of it
        if (!publish || !sameValues(value, saved.values) || !sameFiles(files.fileIds, saved.fileIds)) {
          version = (await save.mutateAsync({ id, change: { ...body, version } })).manage?.version ?? version;
          setSaved({ version, values: value, fileIds: files.fileIds });
          after = 'saved';
        }
        if (publish) {
          version =
            (await act.mutateAsync({ id, action: 'publish', version, urgent: asUrgent })).manage?.version ?? version;
          after = 'published';
          if (pinned) await act.mutateAsync({ id, action: 'pin', version });
        }
      }
      setStep('done');
      router.push(`/notices/${id}`);
    } catch (error) {
      setErrors(fieldErrorKeys(error));
      setFailure({ error, after });
      setStep(after === 'published' ? 'done' : 'open');
    }
  };

  const errorAt = (field: string) => (errors[field] ? noticeFieldText(field, errors[field], t, today) : undefined);
  const label = (field: string) => t(`notices.fields.${field}`);
  const days = noticeDayLimits(today);
  const hasFieldErrors = Object.keys(errors).length > 0;

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        if (!locked && !files.busy) void send(false);
      }}
    >
      <fieldset disabled={locked} className="contents">
        <Card>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            <TextField
              id="notice-title"
              label={label('title')}
              autoComplete="off"
              value={form.title}
              error={errorAt('title')}
              onChange={(e) => set('title', e.target.value)}
            />
            <FormField id="notice-category" label={label('category')} error={errorAt('category')}>
              {(p) => (
                <NativeSelect {...p} value={form.category} onChange={(e) => set('category', e.target.value)}>
                  <option value="">{t('notices.form.choose')}</option>
                  {NOTICE_CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {t(`noticeCategory.${c}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <div className="sm:col-span-2">
              <TextAreaField
                id="notice-text"
                label={label('text')}
                rows={8}
                value={form.text}
                error={errorAt('text')}
                // counted as the server counts it
                hint={t('notices.form.counter', {
                  count: textLength(stripSpaces(normaliseLineBreaks(form.text))),
                  max: NOTICE_LIMITS.textMax.toLocaleString('en-IN'),
                })}
                onChange={(e) => set('text', e.target.value)}
              />
            </div>
            <div className="flex flex-col gap-1.5">
              <DateField
                id="notice-showUntil"
                label={t('notices.form.optional', { field: label('showUntil') })}
                min={days.min}
                max={days.max}
                value={form.showUntil}
                error={errorAt('showUntil')}
                onChange={(e) => set('showUntil', e.target.value)}
              />
              <p className="text-muted-foreground text-sm">{t('notices.form.showUntilHint')}</p>
            </div>
            <div className="flex flex-col gap-3 sm:order-last sm:col-span-2">
              <FileUploadList
                label={t('notices.form.optional', { field: label('files') })}
                hint={t('files.chooseHint', {
                  max: NOTICE_FILE_LIMITS.maxFiles,
                  size: NOTICE_FILE_LIMITS.maxBytes / 1024 / 1024,
                })}
                accept={acceptOf(NOTICE_FILE_LIMITS)}
                limits={NOTICE_FILE_LIMITS}
                items={files.items}
                saveRefused={files.saveRefused}
                error={errorAt('fileIds')}
                disabled={locked}
                onAdd={(added) => {
                  forget('fileIds');
                  files.add(added);
                }}
                onRemove={(item) => {
                  forget('fileIds');
                  files.remove(item);
                }}
              />
              {files.items.some((i) => i.kind === 'PDF' && !i.problem) && (
                <p className="text-sm font-medium" data-testid="pdf-warning">
                  {t('notices.files.pdfWarning')}
                </p>
              )}
            </div>
            {isDraft && (
              <div className="flex flex-col gap-2 sm:pt-5">
                <TickField id="notice-pin" label={t('notices.publish.pin')} checked={pinned} onChange={setPinned} />
                <TickField
                  id="notice-urgent"
                  label={t('notices.publish.urgent')}
                  checked={urgent}
                  onChange={setUrgent}
                />
                <p className="text-muted-foreground text-sm">{t('notices.form.onlyWhenPublished')}</p>
              </div>
            )}
          </CardContent>
        </Card>
        <p className="text-sm font-medium">{t('notices.form.everybody')}</p>
        {!isDraft && <p className="text-muted-foreground text-sm">{t('notices.form.noMessage')}</p>}
        {(hasFieldErrors || files.saveRefused) && <FormAlert>{t('notices.form.fixErrors')}</FormAlert>}
        {(question.problem || (failure && (!hasFieldErrors || failure.after !== 'nothing'))) && (
          <FormAlert>
            <div data-testid="notice-failure">
              {question.problem ?? (
                <FailureText failure={failure!} noticeId={notice?.id} withReason={!hasFieldErrors} />
              )}
            </div>
          </FormAlert>
        )}
      </fieldset>
      {files.busy && (
        <p role="status" className="text-muted-foreground text-sm">
          {t('files.wait')}
        </p>
      )}
      <div className="flex flex-wrap gap-3">
        <Button type="submit" variant={isDraft ? 'outline' : 'default'} disabled={locked || files.busy}>
          {step === 'busy' ? t('notices.form.saving') : isDraft ? t('notices.form.saveDraft') : t('common.save')}
        </Button>
        {isDraft && (
          <Button
            type="button"
            disabled={locked || files.busy}
            onClick={() => {
              if (checked(true)) void question.ask(urgent);
            }}
          >
            {t('notices.action.publish')}
          </Button>
        )}
        <Link href={notice ? `/notices/${notice.id}` : '/notices'} className={buttonVariants({ variant: 'outline' })}>
          {t('common.back')}
        </Link>
      </div>
      {question.dialog}
    </form>
  );
}

/** How far it got, why it stopped, and the way to the notice when this form cannot go on. */
function FailureText({
  failure: { error, after },
  noticeId,
  withReason,
}: {
  failure: Failure;
  noticeId: string | undefined;
  withReason: boolean;
}) {
  const { t } = useTranslation();
  const savedAs = error instanceof ApiError ? error.details.noticeId : undefined;
  const conflict =
    error instanceof ApiError &&
    ['CONCURRENT_MODIFICATION', 'NOTICE_ALREADY_PUBLISHED', 'NOTICE_WITHDRAWN'].includes(error.code);
  const link =
    typeof savedAs === 'string'
      ? { href: `/notices/${savedAs}`, text: t('notices.form.openSaved') }
      : noticeId && (conflict || after === 'published')
        ? { href: `/notices/${noticeId}`, text: t('notices.form.openAgain') }
        : null;
  return (
    <>
      {after !== 'nothing' && (
        <p>{t(after === 'saved' ? 'notices.publish.savedNotPublished' : 'notices.publish.notPinned')}</p>
      )}
      {withReason && <p>{describeNoticeError(error, t)}</p>}
      {link && (
        <Link href={link.href} className="underline underline-offset-4">
          {link.text}
        </Link>
      )}
    </>
  );
}
