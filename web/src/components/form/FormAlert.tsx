import type { ReactNode } from 'react';
import { cn } from '@/lib/utils';

/** A message for the whole form or page (an error from the server, "Please log in again"). */
export function FormAlert({
  children,
  tone = 'error',
  className,
}: {
  children: ReactNode;
  tone?: 'error' | 'info';
  className?: string;
}) {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={cn(
        'rounded-md border px-3 py-2 text-sm',
        tone === 'error' ? 'border-destructive/40 text-destructive' : 'bg-secondary text-secondary-foreground',
        className,
      )}
    >
      {children}
    </div>
  );
}
