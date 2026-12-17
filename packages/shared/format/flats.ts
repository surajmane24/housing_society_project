import type { Translate } from '../api/errors';

/**
 * What the people screens show as the flat of a person (F-003 AC-5.3, 10.3): the labels of his current flats, or "Not linked: <old
 * label>" while a person with a resident role is not linked yet, or nothing for a committee person without a flat.
 */
export function residenceText(
  person: { flatLabels: readonly string[]; legacyFlatLabel?: string | null; roles?: readonly string[] },
  t: Translate,
): string {
  if (person.flatLabels.length > 0) return person.flatLabels.join(', ');
  if (person.legacyFlatLabel) return t('people.notLinked', { label: person.legacyFlatLabel });
  const resident = (person.roles ?? []).some((r) => r === 'OWNER' || r === 'TENANT' || r === 'FAMILY_MEMBER');
  return resident ? t('people.notLinkedNoLabel') : '';
}
