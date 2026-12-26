import Link from 'next/link';
import type { ReactNode } from 'react';

/** Figures side by side on a wide screen, one below the other on a phone. The children are `Figure`s. */
export function FigureList({ children }: { children: ReactNode }) {
  return <dl className="grid gap-3 sm:grid-cols-3">{children}</dl>;
}

/**
 * One number with its label in words, and a line below it. With `link` the number opens the list that shows the same number, and a screen reader
 * hears label, number and where it leads: "Billed, ₹7,71,337.50, open the bills list" (F-012 AC-3.9, 13.8).
 */
export function Figure({
  label,
  value,
  spoken = value,
  sub,
  link,
  testId,
}: {
  label: string;
  value: string;
  /** The value for a screen reader when it reads differently, e.g. "minus ₹12,000.00" for "−₹12,000.00". */
  spoken?: string;
  sub?: ReactNode;
  link?: { href: string; opens: string };
  testId?: string;
}) {
  return (
    <div className="flex min-w-0 flex-col gap-1 rounded-md border p-3 [overflow-wrap:anywhere]" data-testid={testId}>
      <dt className="text-muted-foreground text-sm">{label}</dt>
      <dd className="text-xl font-semibold">
        {link ? (
          <Link
            href={link.href}
            aria-label={`${label}, ${spoken}, ${link.opens}`}
            className="underline decoration-1 underline-offset-4 hover:decoration-2"
          >
            {value}
            <span aria-hidden="true"> ›</span>
          </Link>
        ) : (
          <SpokenAs value={value} spoken={spoken} />
        )}
      </dd>
      {sub && <dd className="text-muted-foreground text-sm">{sub}</dd>}
    </div>
  );
}

/** A value whose sign must also be heard: the minus sign alone is skipped by many screen readers (AC-5.4). */
export function SpokenAs({ value, spoken }: { value: string; spoken: string }) {
  if (value === spoken) return <>{value}</>;
  return (
    <>
      <span aria-hidden="true">{value}</span>
      <span className="sr-only">{spoken}</span>
    </>
  );
}
