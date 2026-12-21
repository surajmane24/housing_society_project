import { fireEvent, screen } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json } from '@/test/server';
import { TestMessageSection } from './TestMessageSection';

const results = {
  results: [
    { channel: 'IN_APP', status: 'SENT' },
    { channel: 'PUSH', status: 'NOT_SENT', reason: 'NOT_SET_UP' },
    { channel: 'EMAIL', status: 'SENT' },
  ],
};
const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  json({ status, code, title: code, type: 'urn:test', ...extra }, status);

describe('test message on the phone (S-36, AC-12.1 to AC-12.3)', () => {
  it('sends a test message and shows each Channel with its reason', async () => {
    const s = fakeServer({ 'POST /api/v1/me/test-notification': () => json(results) });
    await renderApp(<TestMessageSection />, { fetch: s.fetch });
    fireEvent.press(screen.getByTestId('send-test-message'));
    expect(await screen.findByText('Inbox: Sent')).toBeTruthy();
    expect(screen.getByText('Push: Not sent (Not set up on this server)')).toBeTruthy();
    expect(screen.getByText('E-mail: Sent')).toBeTruthy();
    expect(s.count('POST /api/v1/me/test-notification')).toBe(1);
  });

  it('says "Please wait" with the time when the 4th one in an hour is refused', async () => {
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 3000 }),
    });
    await renderApp(<TestMessageSection />, { fetch: s.fetch });
    fireEvent.press(screen.getByTestId('send-test-message'));
    expect(await screen.findByText(/Please wait 50 minutes before you send another one/)).toBeTruthy();
    expect(screen.queryByTestId('test-message-results')).toBeNull();
  });
});
