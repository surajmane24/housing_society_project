import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { TestMessageSection } from './TestMessageSection';

const results = {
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
