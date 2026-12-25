'use client';

import { cn } from '@/lib/utils';

/** One tick with its text next to it: a yes-or-no choice in a form, or a filter of a list. */
export function TickField({
  id,
  label,
  checked,
  disabled,
  onChange,
}: {
  id: string;
  label: string;
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <label htmlFor={id} className={cn('flex items-center gap-2 text-sm font-medium', disabled && 'opacity-60')}>
      <input
        id={id}
        type="checkbox"
        className="size-4 shrink-0"
        checked={checked}
        disabled={disabled}
        onChange={(e) => onChange(e.target.checked)}
      />
      {label}
    </label>
  );
}
