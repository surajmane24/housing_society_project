'use client';

import { ApiError, describeError, describeFailedRead } from '@hsp/shared/api';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';

/** What could not be loaded, with "Try again". A broken connection has its own text; anything else says `text`. */
export function LoadFailed({ error, text, onRetry }: { error: unknown; text: string; onRetry: () => void }) {
  const { t } = useTranslation();
  return (
    <div className="flex flex-col items-start gap-3">
      <FormAlert>
        {error instanceof ApiError && error.isNetworkError
          ? describeError(error, t)
          : describeFailedRead(error, t, text)}
      </FormAlert>
      <Button variant="outline" onClick={onRetry}>
        {t('common.tryAgain')}
      </Button>
    </div>
  );
}

/**
 * One part of a page with its own query: loading, failed or the data. After a failure the older data are not shown any more: a figure is of
 * this moment or it is not there (F-012 AC-3.10, 3.12).
 */
export function Loaded<T>({
  query,
  failedText,
  children,
}: {
  query: { data: T | undefined; isError: boolean; error: unknown; refetch: () => unknown };
  failedText: string;
  children: (data: T) => ReactNode;
}) {
  const { t } = useTranslation();
  if (query.isError) return <LoadFailed error={query.error} text={failedText} onRetry={() => void query.refetch()} />;
  if (query.data === undefined)
    return (
      <p role="status" className="text-muted-foreground">
        {t('common.loading')}
      </p>
    );
  return <>{children(query.data)}</>;
}
