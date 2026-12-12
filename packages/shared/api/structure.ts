import type { HspClient } from './client';
import type { components } from './schema';

export type SocietyProfile = components['schemas']['SocietyProfile'];
export type SocietyProfileInput = components['schemas']['SocietyProfileUpdate'];
export type WingItem = components['schemas']['WingItem'];
export type WingPage = components['schemas']['PageResponseWingItem'];
export type WingCreateInput = components['schemas']['WingCreate'];
export type WingUpdateInput = components['schemas']['WingUpdate'];
export type FlatListItem = components['schemas']['FlatListItem'];
export type FlatDetails = components['schemas']['FlatDetails'];
export type FlatPage = components['schemas']['PageResponseFlatListItem'];
export type FlatInput = components['schemas']['FlatRequest'];
export type FlatType = NonNullable<FlatInput['type']>;
export type FlatUse = NonNullable<FlatInput['use']>;
export type AreaBasis = SocietyProfile['areaBasis'];
export type Occupancy = FlatListItem['occupancy'];

/** The kinds of flat (F-003 Q3), the same names as the backend `FlatType` and the check of V10. */
export const FLAT_TYPES: readonly FlatType[] = [
  'ONE_RK',
  'ONE_BHK',
  'TWO_BHK',
  'THREE_BHK',
  'FOUR_BHK',
  'FIVE_BHK_PLUS',
  'PENTHOUSE',
  'ROW_HOUSE',
  'SHOP',
  'OFFICE',
  'OTHER',
];
export const FLAT_USES: readonly FlatUse[] = ['RESIDENTIAL', 'COMMERCIAL'];
export const OCCUPANCIES: readonly Occupancy[] = ['OWNER_OCCUPIED', 'RENTED', 'VACANT'];
export const AREA_BASES: readonly AreaBasis[] = ['CARPET', 'BUILT_UP', 'SUPER_BUILT_UP'];

/** What the flat form fills in for the use when the type changes; the admin may change it (the server only checks the value). */
export function defaultUseFor(type: FlatType): FlatUse {
  return type === 'SHOP' || type === 'OFFICE' ? 'COMMERCIAL' : 'RESIDENTIAL';
}

/** The states and union territories of India: ISO 3166-2:IN code (without `IN-`) and English name. The backend `IndianState` has the same 36 codes. */
export const INDIAN_STATES: readonly { code: string; name: string }[] = [
  { code: 'AN', name: 'Andaman and Nicobar Islands' },
  { code: 'AP', name: 'Andhra Pradesh' },
  { code: 'AR', name: 'Arunachal Pradesh' },
  { code: 'AS', name: 'Assam' },
  { code: 'BR', name: 'Bihar' },
  { code: 'CH', name: 'Chandigarh' },
  { code: 'CT', name: 'Chhattisgarh' },
  { code: 'DH', name: 'Dadra and Nagar Haveli and Daman and Diu' },
  { code: 'DL', name: 'Delhi' },
  { code: 'GA', name: 'Goa' },
  { code: 'GJ', name: 'Gujarat' },
  { code: 'HP', name: 'Himachal Pradesh' },
  { code: 'HR', name: 'Haryana' },
  { code: 'JH', name: 'Jharkhand' },
  { code: 'JK', name: 'Jammu and Kashmir' },
  { code: 'KA', name: 'Karnataka' },
  { code: 'KL', name: 'Kerala' },
  { code: 'LA', name: 'Ladakh' },
  { code: 'LD', name: 'Lakshadweep' },
  { code: 'MH', name: 'Maharashtra' },
  { code: 'ML', name: 'Meghalaya' },
  { code: 'MN', name: 'Manipur' },
  { code: 'MP', name: 'Madhya Pradesh' },
  { code: 'MZ', name: 'Mizoram' },
  { code: 'NL', name: 'Nagaland' },
  { code: 'OD', name: 'Odisha' },
  { code: 'PB', name: 'Punjab' },
  { code: 'PY', name: 'Puducherry' },
  { code: 'RJ', name: 'Rajasthan' },
  { code: 'SK', name: 'Sikkim' },
  { code: 'TN', name: 'Tamil Nadu' },
  { code: 'TS', name: 'Telangana' },
  { code: 'TR', name: 'Tripura' },
  { code: 'UP', name: 'Uttar Pradesh' },
  { code: 'UK', name: 'Uttarakhand' },
  { code: 'WB', name: 'West Bengal' },
];

export interface FlatFilters {
  search?: string;
  wingId?: string;
  type?: string;
  use?: string;
  occupancy?: string;
  page?: number;
  size?: number;
  /** `label`, `floor`, `area` or `type`, with `,asc` or `,desc`. */
  sort?: string;
}

export interface WingFilters {
  page?: number;
  size?: number;
  /** `code` or `name`, with `,asc` or `,desc`. */
  sort?: string;
}

/** The typed calls of the society, wing and flat APIs. Every screen and hook goes through these (AC-6.4). */

export async function fetchSociety(client: HspClient): Promise<SocietyProfile> {
  const { data } = await client.GET('/api/v1/society');
  if (!data) throw new Error('Empty response');
  return data;
}

export async function saveSociety(client: HspClient, input: SocietyProfileInput): Promise<SocietyProfile> {
  const { data } = await client.PUT('/api/v1/society', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function listWings(client: HspClient, filters: WingFilters): Promise<WingPage> {
  const { page, size, sort } = filters;
  const { data } = await client.GET('/api/v1/wings', {
    params: { query: { ...(page ? { page } : {}), ...(size ? { size } : {}), ...(sort ? { sort: [sort] } : {}) } },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function createWing(client: HspClient, input: WingCreateInput): Promise<WingItem> {
  const { data } = await client.POST('/api/v1/wings', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function updateWing(client: HspClient, id: string, input: WingUpdateInput): Promise<WingItem> {
  const { data } = await client.PUT('/api/v1/wings/{id}', { params: { path: { id } }, body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function deleteWing(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/wings/{id}', { params: { path: { id }, query: { version } } });
}

export async function listFlats(client: HspClient, filters: FlatFilters): Promise<FlatPage> {
  const { search, wingId, type, use, occupancy, page, size, sort } = filters;
  const { data } = await client.GET('/api/v1/flats', {
    params: {
      query: {
        ...(search ? { search } : {}),
        ...(wingId ? { wingId } : {}),
        ...(type ? { type } : {}),
        ...(use ? { use } : {}),
        ...(occupancy ? { occupancy } : {}),
        ...(page ? { page } : {}),
        ...(size ? { size } : {}),
        ...(sort ? { sort: [sort] } : {}),
      },
    },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function fetchFlat(client: HspClient, id: string): Promise<FlatDetails> {
  const { data } = await client.GET('/api/v1/flats/{id}', { params: { path: { id } } });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function createFlat(client: HspClient, input: FlatInput): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function updateFlat(client: HspClient, id: string, input: FlatInput): Promise<FlatDetails> {
  const { data } = await client.PUT('/api/v1/flats/{id}', { params: { path: { id } }, body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function deleteFlat(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/flats/{id}', { params: { path: { id }, query: { version } } });
}
