import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { TestMessageSection } from './TestMessageSection';

const results = {
  id: 't1',
  results: [
    { channel: 'IN_APP', status: 'SENT' },
    { channel: 'PUSH', status: 'NOT_SENT', reason: 'NO_DEVICE' },
    { channel: 'EMAIL', status: 'NOT_SENT', reason: 'NO_CONFIRMED_EMAIL' },
  ],
};

describe('test message (S-36, AC-12.1 to AC-12.3)', () => {
  it('sends one test message and shows each Channel with its reason', async () => {
    const s = fakeServer({ 'POST /api/v1/me/test-notification': () => json(results) });
    renderApp(<TestMessageSection />, { fetch: s.fetch });
    await userEvent.click(screen.getByRole('button', { name: 'Send me a test message' }));
    const list = await screen.findByTestId('test-message-results');
    expect(list).toHaveTextContent('Inbox: Sent');
    expect(list).toHaveTextContent('Push: Not sent (No phone registered)');
    expect(list).toHaveTextContent('E-mail: Not sent (No confirmed e-mail)');
    expect(s.count('POST /api/v1/me/test-notification')).toBe(1);
  });

  it('shows "Sending..." and then the result, without a second message (B-046)', async () => {
    const sending = { id: 't1', results: [results.results[0], { channel: 'EMAIL', status: 'SENDING' }] };
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () => json(sending, 202),
      'GET /api/v1/me/test-notification/t1': () =>
        json(s.count('GET /api/v1/me/test-notification/t1') > 1 ? results : sending),
    });
    renderApp(<TestMessageSection />, { fetch: s.fetch });
    await userEvent.click(screen.getByRole('button', { name: 'Send me a test message' }));
    expect(await screen.findByTestId('test-message-results')).toHaveTextContent('E-mail: Sending...');
    expect(screen.getByRole('button', { name: 'Sending...' })).toBeDisabled();
    await waitFor(
      () =>
        expect(screen.getByTestId('test-message-results')).toHaveTextContent('E-mail: Not sent (No confirmed e-mail)'),
      { timeout: 5_000 },
    );
    expect(screen.getByRole('button', { name: 'Send me a test message' })).toBeEnabled();
    expect(s.count('POST /api/v1/me/test-notification')).toBe(1);
  });

  it('says that the server is busy when its queue is full (B-046)', async () => {
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () => problem(503, 'NOTIFICATIONS_BUSY', { retryAfterSeconds: 60 }),
    });
    renderApp(<TestMessageSection />, { fetch: s.fetch });
    await userEvent.click(screen.getByRole('button', { name: 'Send me a test message' }));
    expect(
      await screen.findByText('The server is busy sending messages. Please try again in a minute.'),
    ).toBeInTheDocument();
  });

  it('says "Please wait" with the time when the 4th one in an hour is refused', async () => {
    const s = fakeServer({
      'POST /api/v1/me/test-notification': () =>
        problem(429, 'RATE_LIMITED', { retryAfterSeconds: 1800, retryAt: '2026-12-21T10:00:00Z' }),
    });
    renderApp(<TestMessageSection />, { fetch: s.fetch });
    await userEvent.click(screen.getByRole('button', { name: 'Send me a test message' }));
    expect(await screen.findByText(/Please wait 30 minutes before you send another one/)).toBeInTheDocument();
    expect(screen.queryByTestId('test-message-results')).not.toBeInTheDocument();
  });

  it('shows a plain error for any other failure', async () => {
    const s = fakeServer({ 'POST /api/v1/me/test-notification': () => problem(500, 'INTERNAL_ERROR') });
    renderApp(<TestMessageSection />, { fetch: s.fetch });
    await userEvent.click(screen.getByRole('button', { name: 'Send me a test message' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
  });
});
