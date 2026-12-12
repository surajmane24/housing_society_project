'use client';

import { todayIst } from '@hsp/shared/format';
import { EARLIEST_DATE } from '@hsp/shared/validation';
import type * as React from 'react';
import { TextField } from '@/components/form/TextField';

type Props = Omit<React.ComponentProps<typeof TextField>, 'type' | 'min' | 'max'>;

/**
 * A business date (design 5.3): the browser's date field, from 1950 to today in IST. The same rule is in the zod schema and on the
 * server; the limits here only help the person pick a valid day.
 */
export function DateField(props: Props) {
  return <TextField {...props} type="date" min={EARLIEST_DATE} max={todayIst()} />;
}
