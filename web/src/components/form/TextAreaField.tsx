import * as React from 'react';
import { FormField } from '@/components/form/FormField';
import { cn } from '@/lib/utils';

type Props = Omit<React.ComponentProps<'textarea'>, 'id'> & {
  id: string;
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
};

/** A labelled multi-line text field with its error; the twin of `TextField`. Works with react-hook-form's `register(name)`. */
export function TextAreaField({ id, label, error, hint, className, ...input }: Props) {
  return (
    <FormField id={id} label={label} error={error} hint={hint}>
      {(fieldProps) => (
        <textarea
          {...fieldProps}
          rows={3}
          className={cn(
            'border-input bg-background w-full rounded-md border px-3 py-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-ring',
            className,
          )}
          {...input}
        />
      )}
    </FormField>
  );
}
