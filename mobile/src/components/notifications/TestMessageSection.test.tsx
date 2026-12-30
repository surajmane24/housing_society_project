import { fireEvent, screen } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json } from '@/test/server';
import { TestMessageSection } from './TestMessageSection';

const results = {
  id: 't1',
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

  it('shows "Sending..." and then the result, without a second message (B-046)', async () => {
    const sending = { id: 't1', results: [results.results[0], { channel: 'EMAIL', status: 'SENDING' }] };
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () => json(sending, 202),
      'GET /api/v1/me/test-notification/t1': () =>
        json(s.count('GET /api/v1/me/test-notification/t1') > 1 ? results : sending),
    });
    await renderApp(<TestMessageSection />, { fetch: s.fetch });
    fireEvent.press(screen.getByTestId('send-test-message'));
    expect(await screen.findByText('E-mail: Sending...')).toBeTruthy();
    expect(await screen.findByText('E-mail: Sent', {}, { timeout: 5_000 })).toBeTruthy();
    expect(s.count('POST /api/v1/me/test-notification')).toBe(1);
  });

  it('says that the server is busy when its queue is full (B-046)', async () => {
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () => problem(503, 'NOTIFICATIONS_BUSY', { retryAfterSeconds: 60 }),
    });
    await renderApp(<TestMessageSection />, { fetch: s.fetch });
    fireEvent.press(screen.getByTestId('send-test-message'));
    expect(await screen.findByText('The server is busy sending messages. Please try again in a minute.')).toBeTruthy();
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
