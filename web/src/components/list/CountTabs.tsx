import { cn } from '@/lib/utils';

/**
 * The parts of one list with the number of entries in each, e.g. "Matched 71 | Check 14". A press shows that part. Plain buttons: every part is
 * reached with the Tab key, and a screen reader hears name, number and which one is shown.
 */
export function CountTabs<K extends string>({
  label,
  tabs,
  value,
  onChange,
}: {
  /** What the parts are, for a screen reader. */
  label: string;
  tabs: readonly { key: K; label: string; count: number }[];
  value: K;
  onChange: (key: K) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2 border-b pb-2">
      {tabs.map((tab) => (
        <button
          key={tab.key}
          type="button"
          aria-pressed={tab.key === value}
          data-testid={`tab-${tab.key}`}
          className={cn(
            'hover:bg-secondary focus-visible:ring-ring inline-flex items-center gap-2 rounded-md border px-3 py-2 text-sm font-medium outline-none focus-visible:ring-2',
            tab.key === value && 'border-primary bg-secondary underline underline-offset-4',
          )}
          onClick={() => onChange(tab.key)}
        >
          {tab.label} <span className="font-semibold">{tab.count}</span>
        </button>
      ))}
    </div>
  );
}
