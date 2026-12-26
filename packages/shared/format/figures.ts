import type { Translate } from '../api/errors';
import type { components } from '../api/schema';
import { DASHBOARD_LINKS } from '../constants';
import { formatInrSigned } from './money';

/** The words around the figures of the dashboard and the reports, the same on web and phone. */

/** An amount that may be negative: as it is shown, and with the word "minus" for a screen reader (F-012 AC-5.4). */
export function signedAmount(amount: string, t: Translate): { value: string; spoken: string } {
  const value = formatInrSigned(amount);
  const negative = value.startsWith('\u2212');
  return { value, spoken: negative ? (t('dashboard.minus', { amount: value.slice(1) }) as string) : value };
}

/** Where a figure leads, for `Figure`: the address and "open the bills list". */
export const leadsTo = (href: string, name: keyof typeof DASHBOARD_LINKS, t: Translate) => ({
  href,
  opens: t(`dashboard.open.${DASHBOARD_LINKS[name].list}`) as string,
});

export const flatsText = (flats: number, t: Translate): string =>
  (flats === 1 ? t('dashboard.flatsOne') : t('dashboard.flats', { flats })) as string;

export const paymentsText = (payments: number, t: Translate): string =>
  (payments === 1
    ? t('dashboard.collections.paymentsOne')
    : t('dashboard.collections.payments', { payments })) as string;

export const closedHowText = (
  { confirmed, auto, withdrawn }: components['schemas']['ComplaintsClosed'],
  t: Translate,
): string => t('dashboard.complaints.closedHow', { confirmed, auto, withdrawn }) as string;
