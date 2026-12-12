import { useState } from 'react';
import type { z } from '@hsp/shared/validation';

/**
 * The small form state of the household screens on the phone: the values, the error of each field and `validate()`, which runs the
 * shared zod schema (the same rule as the web). A field is addressed by its path, for example `person.name`. The server's field
 * errors are put in with `fail()`.
 */
export function useSimpleForm<V extends Record<string, unknown>>(schema: z.ZodType, initial: V) {
  const [values, setValues] = useState<V>(initial);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const set = <K extends keyof V>(name: K, value: V[K]) => setValues((v) => ({ ...v, [name]: value }));
  /** Returns the parsed values, or null after showing every error. */
  const validate = (): V | null => {
    const result = schema.safeParse(values);
    if (result.success) {
      setErrors({});
      return result.data as V;
    }
    const found: Record<string, string> = {};
    for (const issue of result.error.issues) {
      const key = issue.path.map(String).join('.');
      found[key] ??= issue.message;
    }
    setErrors(found);
    return null;
  };
  const fail = (fieldErrors: Record<string, string>) => setErrors((e) => ({ ...e, ...fieldErrors }));
  return { values, set, errors, validate, fail, reset: () => setValues(initial) };
}
