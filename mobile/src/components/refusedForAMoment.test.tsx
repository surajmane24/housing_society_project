import { fireEvent, screen } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { SocietyScreen } from './society/SocietyScreen';

jest.setTimeout(30000);
jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn(), replace: jest.fn() }) }));

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'SOCIETY_VIEW', 'SOCIETY_EDIT'] };
const profile = {
  id: ME.society.id,
  name: 'Green Meadows Society',
  addressLine1: '12 Lake Road',
  city: 'Pune',
  stateCode: 'MH',
  pinCode: '411001',
  areaBasis: 'CARPET',
  profileComplete: true,
  version: 5,
};
const TOO_MANY = 'Too many requests at the same time. Please wait a moment and try again.';
const BUSY =
  'Other changes of your society are being saved right now. Nothing was changed. Please try again in a moment.';
const refused = (limit: string) => problem(429, 'RATE_LIMITED', { limit, retryAfterSeconds: 1 });
const LATER = { timeout: 10000 };

/** The rule of the app on a screen that reads and saves (AC-B120.9). The web app has the same test. */
describe('refused for a moment', () => {
  it('a read is asked again by itself and the person sees the later answer', async () => {
    let reads = 0;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => (++reads < 3 ? refused('requests-at-a-time') : json(profile)),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true, retry: true });
    expect(await screen.findByText('Green Meadows Society', {}, LATER)).toBeOnTheScreen();
    expect(s.count('GET /api/v1/society')).toBe(3);
    expect(screen.queryByText(TOO_MANY)).toBeNull();
  });

  it('after two more tries the text is shown', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => refused('requests-at-a-time'),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true, retry: true });
    expect(await screen.findByText(TOO_MANY, {}, LATER)).toBeOnTheScreen();
    expect(s.count('GET /api/v1/society')).toBe(3);
  });

  it.each([
    ['requests-at-a-time', TOO_MANY],
    ['society-busy', BUSY],
  ])('a change refused with %s is not sent again, keeps the form, and one press sends it once', async (limit, text) => {
    let saves = 0;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => json(profile),
      'PUT /api/v1/society': () =>
        ++saves === 1 ? refused(limit) : json({ ...profile, pinCode: '400001', version: 6 }),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true, retry: true });
    await fireEvent.press(await screen.findByTestId('society-edit', {}, LATER));
    await fireEvent.changeText(screen.getByTestId('society-pinCode'), '400001');
    await fireEvent.press(screen.getByTestId('society-save'));
    expect(await screen.findByText(text)).toBeOnTheScreen();
    await new Promise((resolve) => setTimeout(resolve, 1500)); // longer than the server named
    expect(s.count('PUT /api/v1/society')).toBe(1);
    expect(screen.getByTestId('society-pinCode').props.value).toBe('400001');
    await fireEvent.press(screen.getByTestId('society-save'));
    expect(await screen.findByText('The society profile is saved.')).toBeOnTheScreen();
    expect(s.count('PUT /api/v1/society')).toBe(2);
  });
});
