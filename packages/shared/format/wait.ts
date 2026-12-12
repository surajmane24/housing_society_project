import type { Translate } from '../api/errors';

/** One unit and a whole number: the texts `wait.seconds`, `wait.minutes` and `wait.hours`. */
export interface WaitAmount {
  unit: 'seconds' | 'minutes' | 'hours';
  amount: number;
}

/**
 * How long a person has to wait, as a number that is never too small (F-002/BUG-1). Always rounded UP, so the person
 * is not told a time that is too short:
 * - up to 90 seconds: seconds, rounded up to the next 5 ("45 seconds");
 * - up to 90 minutes: minutes ("50 minutes");
 * - above: hours ("about 23 hours").
 * Each range has at least two of its unit (the smallest values are 5 seconds, 2 minutes, 2 hours), so no singular text
 * and no plural rules are needed.
 */
export function waitAmount(seconds: number): WaitAmount {
  const s = Math.max(1, Math.ceil(Number.isFinite(seconds) ? seconds : 1));
  if (s <= 90) return { unit: 'seconds', amount: Math.max(5, Math.ceil(s / 5) * 5) };
  if (s <= 90 * 60) return { unit: 'minutes', amount: Math.ceil(s / 60) };
  return { unit: 'hours', amount: Math.ceil(s / 3600) };
}

/** The waiting time as a translated text: "45 seconds", "50 minutes", "about 23 hours". Used by every limit message. */
export function formatWait(seconds: number, t: Translate): string {
  const { unit, amount } = waitAmount(seconds);
  return t(`wait.${unit}`, { amount });
}
