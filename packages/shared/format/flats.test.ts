import { describe, expect, it } from 'vitest';
import { residenceText } from './flats';

const t = (key: string, options?: Record<string, unknown>) => `${key}${options ? JSON.stringify(options) : ''}`;

describe('residenceText (AC-5.3, AC-10.3)', () => {
  it('lists the current flats in the given order', () => {
    expect(residenceText({ flatLabels: ['A-302', 'B-101'], roles: ['OWNER'] }, t)).toBe('A-302, B-101');
  });
  it('shows the old label while not linked, and says "Not linked" for a resident without any', () => {
    expect(residenceText({ flatLabels: [], legacyFlatLabel: 'A 302', roles: ['OWNER'] }, t)).toBe(
      'people.notLinked{"label":"A 302"}',
    );
    expect(residenceText({ flatLabels: [], roles: ['TENANT'] }, t)).toBe('people.notLinkedNoLabel');
  });
  it('is empty for a committee person without a flat', () => {
    expect(residenceText({ flatLabels: [], roles: ['TREASURER'] }, t)).toBe('');
  });
});
