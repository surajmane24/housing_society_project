import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { FlatAccountScreen } from './FlatAccountScreen';
import { account } from './paymentTestData';

jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn(), replace: jest.fn() }) }));

const remind = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'DUES_VIEW', 'DUES_REMIND'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };
const TEXT = 'Green Meadows Society: flat BL-101 has dues of ₹2,337.50. Please pay soon.';

const preview = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  totalDues: '2337.50',
  overdueAmount: '1537.50',
  recipients: [
    {
      name: 'Asha Rao',
      relation: 'OWNER',
      inApp: true,
      push: { willSend: true, reason: null },
      email: { willSend: false, reason: 'NO_CONFIRMED_EMAIL' },
    },
    {
      name: 'Ravi Kumar',
      relation: 'TENANT',
      inApp: true,
      push: { willSend: false, reason: 'NO_DEVICE' },
      email: { willSend: true, reason: null },
    },
  ],
  textEn: TEXT,
  lastReminder: null,
  canSend: true,
  blockedReason: null,
  nextAllowedAt: null,
  ...extra,
});

const textOf = (id: string) => {
  const c = screen.getByTestId(id).props.children;
  return Array.isArray(c) ? c.join('') : String(c);
};
const allText = () => JSON.stringify(screen.toJSON());

describe('send reminder on the phone (S-40; F-010 US-14)', () => {
  it('shows the people with their channels, the English text and the note, sends once and says to how many', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(remind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/flat-accounts/f1/reminder': () => json(preview()),
      'POST /api/v1/flat-accounts/f1/reminder': () => json({ recipients: 2, sentAt: '2026-12-21T05:00:00Z' }),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('send-reminder-open'));
    await screen.findByTestId('send-reminder-recipients');
    const all = allText();
    expect(all).toContain('Asha Rao');
    expect(all).toContain('inbox · push · e-mail (no confirmed e-mail)');
    expect(all).toContain('inbox · push (no phone registered) · e-mail');
    expect(textOf('send-reminder-text')).toBe(TEXT);
    expect(all).toContain('Each person gets it in their own language, with the amounts they can see');
    expect(textOf('send-reminder-last')).toBe('Last reminder: none');
    await fireEvent.press(screen.getByTestId('send-reminder-confirm'));
    await screen.findByTestId('send-reminder-sent');
    expect(textOf('send-reminder-sent')).toBe('Reminder sent to 2 people');
    expect(s.count('POST /api/v1/flat-accounts/f1/reminder')).toBe(1);
    expect(screen.queryByTestId('send-reminder-confirm')).toBeNull();
  });

  it('a new opening sends with a new request key', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(remind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/flat-accounts/f1/reminder': () => json(preview()),
      'POST /api/v1/flat-accounts/f1/reminder': () => json({ recipients: 2, sentAt: '2026-12-21T05:00:00Z' }),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    for (let i = 0; i < 2; i++) {
      await fireEvent.press(await screen.findByTestId('send-reminder-open'));
      await fireEvent.press(await screen.findByTestId('send-reminder-confirm'));
      await screen.findByTestId('send-reminder-sent');
      await fireEvent.press(screen.getByTestId('send-reminder-close'));
    }
    const keys = s.calls
      .filter((c) => c.key === 'POST /api/v1/flat-accounts/f1/reminder')
      .map((c) => (c.body as { requestKey: string }).requestKey);
    expect(keys).toHaveLength(2);
    expect(keys[0]).not.toBe(keys[1]);
  });

  it('within 24 hours: says when it can be sent again and cannot send; after a 429 it shows the fresh state', async () => {
    let n = 0;
    const s = fakeServer({
      'GET /api/v1/me': () => json(remind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/flat-accounts/f1/reminder': () =>
        json(
          ++n === 1
            ? preview()
            : preview({
                canSend: false,
                blockedReason: 'REMINDED_RECENTLY',
                lastReminder: { at: '2026-12-21T04:30:00Z', recipients: 2 },
                nextAllowedAt: '2026-12-22T04:30:00Z',
              }),
        ),
      'POST /api/v1/flat-accounts/f1/reminder': () => problem(429, 'RATE_LIMITED', { reason: 'REMINDED_RECENTLY' }),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('send-reminder-open'));
    await fireEvent.press(await screen.findByTestId('send-reminder-confirm'));
    await waitFor(() => expect(allText()).toContain('you can send again after 22-Dec-2026'));
    expect(allText()).not.toContain('new code');
    expect(screen.getByTestId('send-reminder-confirm').props.accessibilityState.disabled).toBe(true);
  });

  it('nobody to notify: points to "Reminder text" and cannot send', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(remind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/flat-accounts/f1/reminder': () =>
        json(preview({ canSend: false, blockedReason: 'NOBODY', recipients: [] })),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('send-reminder-open'));
    await waitFor(() =>
      expect(allText()).toContain('Nobody in this flat can receive HSP messages. Use Reminder text.'),
    );
    expect(screen.getByTestId('send-reminder-confirm').props.accessibilityState.disabled).toBe(true);
  });

  it('is not offered without DUES_REMIND; "Reminder text" stays', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByTestId('reminder-open');
    expect(screen.queryByTestId('send-reminder-open')).toBeNull();
  });
});
