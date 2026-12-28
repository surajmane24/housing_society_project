import { describe, expect, it } from 'vitest';
import en from '../i18n/locales/en.json';
import spec from './openapi.json';

/** B-089 (AC-B089.4, .7, D-5): only the operator frees a number, with a command at the server. */
describe('freeing a number', () => {
  const FREE =
    /\b(free|unlock|unblock|release|open)[-_ ]?(the |a |this )?(number|mobile)|number[-_ ]?freed|operator[-_ ]?pass|network[-_ ]?address/i;

  it('has no address, no field and no text in the contract', () => {
    expect(Object.keys(spec.paths).length).toBeGreaterThan(50);
    expect(Object.keys(spec.paths).filter((p) => FREE.test(p) || /unlock|unblock|free-/i.test(p))).toEqual([]);
    expect(JSON.stringify(spec)).not.toMatch(FREE);
  });

  it('has no text on any screen', () => {
    expect(JSON.stringify(en)).not.toMatch(FREE);
  });
});
