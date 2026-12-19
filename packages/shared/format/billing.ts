import { formatArea } from './area';
import { formatInr } from './money';

/**
 * How a bill line was worked out, as printed on the bill (F-004 AC-12.2): `850.00 sq.ft × ₹2.75`, `2 × ₹500.00`, or the
 * word for "fixed". The quantity and the rate are decimal strings from the API, never floats.
 */
export function billLineBasis(
  line: { method?: string | undefined; quantity?: string | undefined; rate?: string | undefined },
  fixedText: string,
): string {
  if (line.method === 'FIXED_PER_FLAT' || line.quantity === undefined || line.rate === undefined) return fixedText;
  const rate = formatInr(line.rate);
  if (line.method === 'PER_SQFT') return `${formatArea(line.quantity)} × ${rate}`;
  return `${line.quantity.replace(/\.0+$/, '')} × ${rate}`;
}

/** The rates of a head as one short text: `Residential ₹2.75 · Commercial ₹5.00`, or `₹500.00 per unit`. */
export function rateText(
  rate:
    | { residentialRate?: string | undefined; commercialRate?: string | undefined; unitRate?: string | undefined }
    | undefined,
  words: { residential: string; commercial: string; perUnit: string },
): string {
  if (!rate) return '';
  const parts: string[] = [];
  if (rate.unitRate) parts.push(`${formatInr(rate.unitRate)} ${words.perUnit}`);
  if (rate.residentialRate) parts.push(`${words.residential} ${formatInr(rate.residentialRate)}`);
  if (rate.commercialRate) parts.push(`${words.commercial} ${formatInr(rate.commercialRate)}`);
  return parts.join(' · ');
}
