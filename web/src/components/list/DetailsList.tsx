import type { ReactNode } from 'react';

/** One label and value of a details block. */
export function DetailsRow({ label, children, testId }: { label: string; children: ReactNode; testId?: string }) {
  return (
    <div className="min-w-0">
      <dt className="text-muted-foreground text-sm">{label}</dt>
      <dd className="font-medium [overflow-wrap:anywhere]" data-testid={testId}>
        {children}
      </dd>
    </div>
  );
}

/** The details of one thing as labelled values in two columns on a wide screen: person, society, flat. */
export function DetailsList({ rows }: { rows: { key: string; label: string; value: ReactNode; testId?: string }[] }) {
  return (
    <dl className="grid gap-4 sm:grid-cols-2">
      {rows.map((r) => (
        <DetailsRow key={r.key} label={r.label} {...(r.testId ? { testId: r.testId } : {})}>
          {r.value}
        </DetailsRow>
      ))}
    </dl>
  );
}
