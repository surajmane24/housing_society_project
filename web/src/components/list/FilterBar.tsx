'use client';

import { useEffect, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { Input } from '@/components/ui/input';

/** The row of filters above a list. The children are `SearchFilter` and `SelectFilter` (or any other control). */
export function FilterBar({ children }: { children: ReactNode }) {
  return <div className="grid gap-3 sm:grid-cols-[2fr_1fr_1fr]">{children}</div>;
}

/** Search text: the list is asked 300 ms after the last key, not on every letter. The text is never put into the page address. */
export function SearchFilter({
  id,
  label,
  placeholder,
  maxLength = 100,
  value,
  onChange,
}: {
  id: string;
  label: string;
  placeholder?: string;
  /** The longest text the server takes. */
  maxLength?: number;
  value: string;
  onChange: (text: string) => void;
}) {
  const [text, setText] = useState(value);
  useEffect(() => setText(value), [value]);
  useEffect(() => {
    if (text === value) return;
    const timer = setTimeout(() => onChange(text), 300);
    return () => clearTimeout(timer);
  }, [text, value, onChange]);
  return (
    <FormField id={id} label={label}>
      {(fieldProps) => (
        <Input
          {...fieldProps}
          type="search"
          value={text}
          placeholder={placeholder}
          maxLength={maxLength}
          autoComplete="off"
          onChange={(e) => setText(e.target.value)}
        />
      )}
    </FormField>
  );
}

export function SelectFilter({
  id,
  label,
  value,
  options,
  allLabel,
  onChange,
}: {
  id: string;
  label: string;
  value: string;
  options: { value: string; label: string }[];
  /** The text of "no filter"; "All" when not given. */
  allLabel?: string;
  onChange: (value: string) => void;
}) {
  const { t } = useTranslation();
  return (
    <FormField id={id} label={label}>
      {(fieldProps) => (
        <NativeSelect {...fieldProps} value={value} onChange={(e) => onChange(e.target.value)}>
          <option value="">{allLabel ?? t('common.all')}</option>
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </NativeSelect>
      )}
    </FormField>
  );
}

/** A date (YYYY-MM-DD) as a filter, e.g. "Received from" and "until". Empty means no limit. */
export function DateFilter({
  id,
  label,
  value,
  onChange,
}: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
}) {
  return (
    <FormField id={id} label={label}>
      {(fieldProps) => <Input {...fieldProps} type="date" value={value} onChange={(e) => onChange(e.target.value)} />}
    </FormField>
  );
}
