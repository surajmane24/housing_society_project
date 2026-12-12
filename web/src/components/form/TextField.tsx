import * as React from 'react';
import { FormField } from '@/components/form/FormField';
import { Input } from '@/components/ui/input';

type Props = Omit<React.ComponentProps<'input'>, 'id'> & {
  id: string;
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
};

/** A labelled text input with its error. Works with react-hook-form's `register(name)` spread into it. */
export function TextField({ id, label, error, hint, ...input }: Props) {
  return (
    <FormField id={id} label={label} error={error} hint={hint}>
      {(fieldProps) => <Input {...fieldProps} {...input} />}
    </FormField>
  );
}
