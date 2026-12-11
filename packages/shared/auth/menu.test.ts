import { describe, expect, it } from 'vitest';
import { hasPermission, visibleMenu } from './menu';

describe('menu (AC-3.2)', () => {
  it('a resident sees home and profile, not people', () => {
    const paths = visibleMenu(['PROFILE_OWN', 'SESSION_OWN']).map((i) => i.path);
    expect(paths).toEqual(['/', '/profile']);
  });

  it('a person with PEOPLE_VIEW also sees people', () => {
    expect(visibleMenu(['PEOPLE_VIEW']).map((i) => i.path)).toContain('/people');
  });

  it('hasPermission: no permission needed means yes', () => {
    expect(hasPermission([], undefined)).toBe(true);
    expect(hasPermission([], 'PEOPLE_VIEW')).toBe(false);
  });
});
