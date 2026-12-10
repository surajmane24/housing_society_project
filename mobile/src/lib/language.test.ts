import { pickLanguage } from './language';

describe('pickLanguage', () => {
  it('maps hi-IN to hi', () => expect(pickLanguage(['hi-IN', 'en'])).toBe('hi'));
  it('skips unsupported languages', () => expect(pickLanguage(['fr', null, 'mr'])).toBe('mr'));
  it('defaults to English', () => expect(pickLanguage([])).toBe('en'));
});
