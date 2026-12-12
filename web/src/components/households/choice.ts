import type { PersonChoice } from '@hsp/shared/api';
import { normalizeMobile, type PersonChoiceInput } from '@hsp/shared/validation';

/** The person of the form as the API wants it: an existing member, or name and normalised number; empty parts are left out. */
export function toChoice(value: PersonChoiceInput): PersonChoice {
  if (value.memberId) return { memberId: value.memberId, ...(value.reactivate ? { reactivate: true } : {}) };
  const mobile = value.mobile?.trim() ?? '';
  return { name: value.name?.trim() ?? '', mobile: normalizeMobile(mobile) ?? mobile };
}
