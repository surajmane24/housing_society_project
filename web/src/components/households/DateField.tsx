'use client';

import { formatDateOnly, todayIst } from '@hsp/shared/format';
import { EARLIEST_DATE } from '@hsp/shared/validation';
import * as React from 'react';
import { TextField } from '@/components/form/TextField';

type Props = Omit<React.ComponentProps<typeof TextField>, 'type'>;

/**
 * A business date (design 5.3): the browser's date field, from 1950 (or `min`) to today in IST (or `max`). The same rule is in the zod schema and on the
 * server; the limits here only help the person pick a valid day.
 *
 * F-003/BUG-6: the browser shows the date in its own language (month first in en-US, so "12/10/2026" is 10 December). The chosen day
 * is therefore also written under the field as "10-Dec-2026", like everywhere else in the app. The stored value stays `yyyy-mm-dd`.
 */
export function DateField({ onChange, ref, hint, min = EARLIEST_DATE, max = todayIst(), ...props }: Props) {
  const [chosen, setChosen] = React.useState('');
  const own = React.useRef<HTMLInputElement | null>(null);
  const setRef = React.useCallback(
    (el: HTMLInputElement | null) => {
      own.current = el;
      if (typeof ref === 'function') ref(el);
      else if (ref) (ref as React.RefObject<HTMLInputElement | null>).current = el;
      // a value that the form set (an existing date to correct) is shown too
      if (el) setChosen(el.value);
    },
    [ref],
  );
  const text = /^\d{4}-\d{2}-\d{2}$/.test(chosen) ? formatDateOnly(chosen) : undefined;
  return (
    <TextField
      {...props}
      ref={setRef}
      hint={hint ?? text}
      type="date"
      min={min}
      max={max}
      onChange={(event) => {
        setChosen(event.target.value);
        return onChange?.(event);
      }}
    />
  );
}
