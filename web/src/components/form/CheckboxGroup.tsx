'use client';

import { cn } from '@/lib/utils';

/** A group of checkboxes with one legend and one error, for "choose one or more" (the roles of a person). */
export function CheckboxGroup({
  id,
  legend,
  options,
  value,
  onChange,
  error,
  disabled,
  hint,
}: {
  id: string;
  legend: string;
  options: { value: string; label: string }[];
  value: string[];
  onChange: (value: string[]) => void;
  error?: string | undefined;
  disabled?: boolean;
  hint?: string | undefined;
}) {
  const describedBy = [hint ? `${id}-hint` : null, error ? `${id}-error` : null].filter(Boolean).join(' ') || undefined;
  return (
    <fieldset
      className="flex flex-col gap-2"
      aria-describedby={describedBy}
      aria-invalid={Boolean(error)}
      disabled={disabled}
    >
      <legend className="mb-1 text-sm leading-none font-medium">{legend}</legend>
      <div className="grid gap-2 sm:grid-cols-2">
        {options.map((o) => {
          const checked = value.includes(o.value);
          return (
            <label key={o.value} className={cn('flex items-center gap-2 text-sm', disabled && 'opacity-60')}>
              <input
                type="checkbox"
                className="size-4"
                checked={checked}
                value={o.value}
                onChange={() => onChange(checked ? value.filter((v) => v !== o.value) : [...value, o.value])}
              />
              {o.label}
            </label>
          );
        })}
      </div>
      {hint && (
        <p id={`${id}-hint`} className="text-muted-foreground text-sm">
          {hint}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} role="alert" className="text-destructive text-sm">
          {error}
        </p>
      )}
    </fieldset>
  );
}
