/**
 * Formats a decimal string as Indian rupees: "123456.5" -> "₹1,23,456.50" (AC-7.6).
 * Works on the string, never on floats (money is a string in the API, ADR-005).
 * More than 2 decimals or a non-decimal input is rejected: amounts are rounded by the backend, not here.
 */
export function formatInr(amount: string): string {
  const m = /^(-)?(\d+)(?:\.(\d{1,2}))?$/.exec(amount.trim());
  if (!m) throw new RangeError(`Not a valid INR amount: "${amount}"`);
  const [, sign, intPartRaw = '0', frac = ''] = m;
  const intPart = intPartRaw.replace(/^0+(?=\d)/, '');
  const grouped = groupIndian(intPart);
  const decimals = frac.padEnd(2, '0');
  const negative = sign === '-' && !/^0+$/.test(intPart + decimals) ? '-' : '';
  return `${negative}₹${grouped}.${decimals}`;
}

function groupIndian(digits: string): string {
  if (digits.length <= 3) return digits;
  const last3 = digits.slice(-3);
  const rest = digits.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
  return `${rest},${last3}`;
}

/** `formatInr` for an amount that may be negative, such as "Received minus spent": "−₹12,000.00" with a real minus sign (U+2212), not a hyphen (F-012 AC-5.4). */
export function formatInrSigned(amount: string): string {
  return formatInr(amount).replace(/^-/, '\u2212');
}
