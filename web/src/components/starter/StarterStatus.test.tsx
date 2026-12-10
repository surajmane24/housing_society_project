import { createHspClient } from '@hsp/shared/api';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { Providers } from '@/app/providers';
import { StarterStatus } from './StarterStatus';

function renderWith(fetchImpl: () => Promise<Response>) {
  const client = createHspClient({ baseUrl: 'http://api.test', fetch: vi.fn(fetchImpl) as unknown as typeof fetch });
  return render(
    <Providers client={client}>
      <StarterStatus />
    </Providers>,
  );
}
const up = async () => new Response('{"status":"UP"}', { headers: { 'content-type': 'application/json' } });
const down = async () => {
  throw new TypeError('Failed to fetch');
};

describe('StarterStatus (AC-7.1, 7.2, 7.4, 7.5)', () => {
  it('shows the app name, the version and "Connected" when the API answers (through the shared client)', async () => {
    renderWith(up);
    expect(screen.getByText('HSP')).toBeInTheDocument();
    expect(screen.getByTestId('app-version')).toHaveTextContent(/\d+\.\d+\.\d+/);
    await waitFor(() => expect(screen.getByTestId('api-status')).toHaveTextContent('Connected'));
  });

  it('shows "Not reachable" when the API is down, without crashing', async () => {
    renderWith(down);
    await waitFor(() => expect(screen.getByTestId('api-status')).toHaveTextContent('Not reachable'), { timeout: 4000 });
  });

  it('switching to Hindi changes the text and shows the conjunct test line; missing keys fall back to English', async () => {
    const user = userEvent.setup();
    renderWith(up);
    await waitFor(() => expect(screen.getByTestId('api-status')).toHaveTextContent('Connected'));
    await user.click(screen.getByRole('combobox'));
    await user.click(await screen.findByRole('option', { name: 'हिन्दी' }));
    await waitFor(() => expect(screen.getByTestId('api-status')).toHaveTextContent('जुड़ा हुआ'));
    expect(screen.getByTestId('devanagari-line')).toHaveTextContent('हिंदी परीक्षण — क्षत्रिय, ज्ञान, श्री');
    // "starter.version" is not translated in hi.json: English is shown instead of the raw key
    expect(screen.getByText(/^Version:/)).toBeInTheDocument();
    expect(window.localStorage.getItem('hsp.lang')).toBe('hi');
  });

  it('starts in the saved language', async () => {
    window.localStorage.setItem('hsp.lang', 'mr');
    renderWith(up);
    await waitFor(() => expect(screen.getByTestId('devanagari-line')).toHaveTextContent('मराठी चाचणी — ळ, क्ष, ज्ञ'));
  });
});
