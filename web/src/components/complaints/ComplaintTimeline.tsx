'use client';

import { formatDateTime, removedText } from '@hsp/shared/format';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { PlainLine, PlainText } from '@/components/text/PlainText';
import { cn } from '@/lib/utils';

/** One line of the history. The screen of each view makes it from its own type of entry. */
export interface TimelineLine {
  id: string;
  at: string;
  /** "You", "Committee", "HSP", or for a handler the name. */
  by: string;
  /** What happened, as words. */
  what: string;
  /** Only handlers read it; it looks different and says so. */
  internal?: boolean;
  /** Facts of HSP about it, never a text of a person. */
  facts?: string[];
  /** What a person wrote. */
  text?: string | null | undefined;
  /** The text was taken away then. */
  textRemovedAt?: string | null | undefined;
  photos?: ReactNode;
  /** "Remove" at the text. */
  action?: ReactNode;
}

/** The history with the comments, oldest first (AC-4.3, AC-6.5): the same look for both views. */
export function ComplaintTimeline({ lines }: { lines: TimelineLine[] }) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4" aria-labelledby="history-title">
      <h2 id="history-title" className="text-lg font-semibold">
        {t('complaints.history.title')}
      </h2>
      <ol className="flex flex-col gap-4" data-testid="complaint-history">
        {lines.map((line) => (
          <li
            key={line.id}
            className={cn(
              'flex flex-col gap-2 border-l-4 py-1 pl-4',
              line.internal && 'bg-secondary rounded-r-md border-dashed border-amber-600 py-3 pr-3',
            )}
            data-internal={line.internal ? 'true' : undefined}
          >
            <div className="text-sm [overflow-wrap:anywhere]">
              <p>
                <span className="font-semibold">
                  <PlainLine text={line.by} />
                </span>
                {' · '}
                <span className="font-medium">{line.what}</span>
              </p>
              <p className="text-muted-foreground">{formatDateTime(line.at)}</p>
            </div>
            {line.facts?.map((fact) => (
              <p key={fact} className="text-sm [overflow-wrap:anywhere]">
                {fact}
              </p>
            ))}
            {line.textRemovedAt ? (
              <p className="text-muted-foreground text-sm italic">{removedText(line.textRemovedAt, t)}</p>
            ) : (
              line.text && <PlainText text={line.text} />
            )}
            {line.photos}
            {line.action}
          </li>
        ))}
      </ol>
    </section>
  );
}
