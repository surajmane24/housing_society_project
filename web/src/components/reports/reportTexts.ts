import type { ComplaintsClosed } from '@hsp/shared/api';
import { DASHBOARD_LINKS } from '@hsp/shared/constants';
import { formatInrSigned } from '@hsp/shared/format';
import type { TFunction } from 'i18next';

/** An amount that may be negative: as it is shown, and with the word "minus" for a screen reader (F-012 AC-5.4). */
export function signedAmount(amount: string, t: TFunction): { value: string; spoken: string } {
  const value = formatInrSigned(amount);
  return { value, spoken: value.startsWith('\u2212') ? t('dashboard.minus', { amount: value.slice(1) }) : value };
}

/** Where a figure leads, for `Figure`: the address and "open the bills list". */
export const leadsTo = (href: string, name: keyof typeof DASHBOARD_LINKS, t: TFunction) => ({
  href,
  opens: t(`dashboard.open.${DASHBOARD_LINKS[name].list}`),
});

export const flatsText = (flats: number, t: TFunction): string =>
  flats === 1 ? t('dashboard.flatsOne') : t('dashboard.flats', { flats });

export const closedHowText = ({ confirmed, auto, withdrawn }: ComplaintsClosed, t: TFunction): string =>
  t('dashboard.complaints.closedHow', { confirmed, auto, withdrawn });
