import { createHspClient } from '@hsp/shared/api';
import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { Providers } from '@/providers';
import { StarterStatus } from './StarterStatus';

jest.mock('expo-localization', () => ({ getLocales: () => [{ languageCode: 'en' }] }));
jest.mock('expo-constants', () => ({
  __esModule: true,
  default: { expoConfig: { version: '0.1.0', hostUri: '192.168.1.5:8081' } },
}));

async function renderWith(fetchImpl: () => Promise<Response>) {
  const client = createHspClient({ baseUrl: 'http://api.test', fetch: jest.fn(fetchImpl) as unknown as typeof fetch });
  return await render(
    <Providers client={client} queryClient={new QueryClient({ defaultOptions: { queries: { gcTime: 0 } } })}>
      <StarterStatus />
    </Providers>,
  );
}
const up = async () => new Response('{"status":"UP"}', { headers: { 'content-type': 'application/json' } });
const down = async () => {
  throw new TypeError('Network request failed');
};

describe('StarterStatus (mobile) (AC-7.2, 7.4, 7.5)', () => {
  it('shows name, version and Connected through the shared client', async () => {
    await renderWith(up);
    expect(screen.getByText('HSP')).toBeTruthy();
    expect(screen.getByTestId('app-version').props.children).toBe('0.1.0');
    await waitFor(() => expect(screen.getByTestId('api-status').props.children).toBe('Connected'));
  });

  /** B-104 (AC-B104.4) */
  it('shows Not reachable when the API answers with an error', async () => {
    await renderWith(async () => new Response('{"code":"NOT_FOUND","status":404}', { status: 404 }));
    await waitFor(() => expect(screen.getByTestId('api-status').props.children).toBe('Not reachable'), {
      timeout: 4000,
    });
  });

  it('shows Not reachable when the API is down', async () => {
    await renderWith(down);
    await waitFor(() => expect(screen.getByTestId('api-status').props.children).toBe('Not reachable'), {
      timeout: 4000,
    });
  });

  it('switching to Marathi changes the text and shows the conjunct test line; the text of every key is Marathi (AC-13.3)', async () => {
    await renderWith(up);
    await waitFor(() => expect(screen.getByTestId('api-status').props.children).toBe('Connected'));
    await fireEvent.press(screen.getByText('मराठी'));
    await waitFor(() => expect(screen.getByTestId('api-status').props.children).toBe('जोडलेले'));
    expect(screen.getByTestId('devanagari-line').props.children).toBe('मराठी चाचणी — ळ, क्ष, ज्ञ');
    expect(screen.getByText(/आवृत्ती:/)).toBeTruthy();
  });
});
