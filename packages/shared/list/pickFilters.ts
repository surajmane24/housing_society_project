/** What the address of a page brings along: Next.js on the web and Expo Router on the phone give the same shape. */
export type LinkParams = Readonly<Record<string, string | readonly string[] | undefined>>;

/** Which values a filter may have: a fixed list, or a check. */
type Allowed = readonly string[] | ((value: string) => boolean);

/**
 * The filters a list takes from its address, by name. A value that is not allowed, a name that is not in `spec` and a filter that is given
 * twice are ignored: a made-up address opens the list as from the menu. `all` switches a filter off that is set when the list opens
 * (`month=all`). (F-012 AC-3.9, first used by the expenses list, F-007 AC-7.4)
 */
export function pickFilters<K extends string>(
  params: LinkParams,
  spec: Readonly<Record<K, Allowed>>,
): Partial<Record<K, string>> {
  const picked: Partial<Record<K, string>> = {};
  for (const name of Object.keys(spec) as K[]) {
    const value = params[name];
    if (typeof value !== 'string') continue;
    const allowed: Allowed = spec[name];
    if (value === 'all') picked[name] = '';
    else if (typeof allowed === 'function' ? allowed(value) : allowed.includes(value)) picked[name] = value;
  }
  return picked;
}

export const isMonth = (value: string) => /^20\d{2}-(0[1-9]|1[0-2])$/.test(value);

export const isId = (value: string) => /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value);

/** A day that exists, in the years the server takes. */
export function isDay(value: string): boolean {
  if (!/^20\d{2}-\d{2}-\d{2}$/.test(value)) return false;
  const day = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(day.getTime()) && day.toISOString().startsWith(value);
}
