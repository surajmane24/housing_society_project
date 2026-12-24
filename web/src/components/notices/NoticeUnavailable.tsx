'use client';

import { ApiError, describeNoticeError, isNoticeGone, isNotLinked } from '@hsp/shared/api';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { buttonVariants } from '@/components/ui/button';

/** The server refused the notice: what was read before must not stay on the page (AC-10.9). A broken connection is not a refusal. */
export const isRefused = (error: unknown): boolean =>
  error instanceof ApiError && error.status >= 400 && error.status < 500;

/** AC-10.4: a person whom the committee has not linked to a flat (yet, or not any more). Not an error. */
export function NoticesNotLinked() {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4" data-testid="notices-not-linked">
      <h1 className="text-2xl font-semibold">{t('notices.title')}</h1>
      <p>{t('errors.NOTICES_NOT_LINKED')}</p>
    </section>
  );
}

/** Instead of a notice that cannot be shown: withdrawn, expired or unknown (AC-6.6, 10.5), not linked (AC-10.4), or not loaded. */
export function NoticeUnavailable({ error }: { error: unknown }) {
  const { t } = useTranslation();
  if (isNotLinked(error)) return <NoticesNotLinked />;
  return (
    <section className="flex flex-col items-start gap-4">
      {isNoticeGone(error) ? (
        <h1 className="text-2xl font-semibold" data-testid="notice-gone">
          {t('notices.notAvailable')}
        </h1>
      ) : (
        <FormAlert>{describeNoticeError(error, t)}</FormAlert>
      )}
      <Link href="/notices" className={buttonVariants({ variant: 'outline' })}>
        {t('notices.back')}
      </Link>
    </section>
  );
}
