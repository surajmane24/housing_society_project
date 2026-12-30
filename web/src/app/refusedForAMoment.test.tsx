import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { SocietyScreen } from '@/components/society/SocietyScreen';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SOCIETY_VIEW', 'SOCIETY_EDIT'] };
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

/** The real rule of the app (`Providers`), on a screen that reads and saves (AC-B120.9). The phone has the same test. */
describe('refused for a moment', () => {
  it('a read is asked again by itself and the person sees the later answer', async () => {
    let reads = 0;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => (++reads < 3 ? refused('requests-at-a-time') : json(profile)),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('society-profile-name', {}, { timeout: 8000 })).toHaveTextContent(
      'Green Meadows Society',
    );
    expect(s.count('GET /api/v1/society')).toBe(3);
    expect(screen.queryByText(TOO_MANY)).not.toBeInTheDocument();
  }, 15_000);

  it('after two more tries the text is shown', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => refused('requests-at-a-time'),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    expect(await screen.findByText(TOO_MANY, {}, { timeout: 8000 })).toBeInTheDocument();
    expect(s.count('GET /api/v1/society')).toBe(3);
  }, 15_000);

  it.each([
    ['requests-at-a-time', TOO_MANY],
    ['society-busy', BUSY],
  ])(
    'a change refused with %s is not sent again, keeps the form, and one press sends it once',
    async (limit, text) => {
      let saves = 0;
      const s = fakeServer({
        'GET /api/v1/me': () => json(admin),
        'GET /api/v1/society': () => json(profile),
        'PUT /api/v1/society': () =>
          ++saves === 1 ? refused(limit) : json({ ...profile, city: 'Mumbai', version: 6 }),
      });
      renderApp(<SocietyScreen />, { fetch: s.fetch });
      await userEvent.click(await screen.findByRole('button', { name: 'Edit profile' }));
      const pin = screen.getByLabelText('PIN code');
      await userEvent.clear(pin);
      await userEvent.type(pin, '400001');
      await userEvent.click(screen.getByRole('button', { name: 'Save' }));
      expect(await screen.findByText(text)).toBeInTheDocument();
      await new Promise((resolve) => setTimeout(resolve, 1500)); // longer than the server named
      expect(s.count('PUT /api/v1/society')).toBe(1);
      expect(screen.getByLabelText('PIN code')).toHaveValue('400001');
      await userEvent.click(screen.getByRole('button', { name: 'Save' }));
      expect(await screen.findByText('The society profile is saved.')).toBeInTheDocument();
      expect(s.count('PUT /api/v1/society')).toBe(2);
    },
    15_000,
  );
});
