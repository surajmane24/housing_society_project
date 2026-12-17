'use client';

import { useId, useRef } from 'react';
import { cn } from '@/lib/utils';

/**
 * One file chooser for the app (F-003 S-17): a label, the native file input (works with the keyboard and screen readers), the
 * name of the chosen file and one error line. It does not read or check the file: the screen decides what is allowed.
 */
export function FileUpload({
  label,
  accept,
  file,
  error,
  disabled,
  chosenText,
  onSelect,
  className,
}: {
  label: string;
  accept: string;
  file: File | null;
  error?: string | undefined;
  disabled?: boolean;
  /** "Chosen file: x", already translated. */
  chosenText?: string | undefined;
  onSelect: (file: File | null) => void;
  className?: string;
}) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  return (
    <div className={cn('space-y-2', className)}>
      <label htmlFor={id} className="block text-sm font-medium">
        {label}
      </label>
      <input
        ref={input}
        id={id}
        type="file"
        accept={accept}
        disabled={disabled}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-error` : undefined}
        className="block w-full max-w-md cursor-pointer rounded-md border border-input bg-background px-3 py-2 text-sm file:mr-3 file:rounded file:border-0 file:bg-secondary file:px-3 file:py-1 file:text-sm"
        onChange={(e) => {
          onSelect(e.target.files?.[0] ?? null);
          // the same file chosen again after a correction must be noticed
          if (input.current) input.current.value = '';
        }}
      />
      {file && !error && chosenText && <p className="text-sm text-muted-foreground">{chosenText}</p>}
      {error && (
        <p id={`${id}-error`} role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
