import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { fakeServer, json, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { WelcomeScreen } from './WelcomeScreen';

const ACTIVATION = 'POST /api/v1/me/activation';
const invited = { ...ME, status: 'INVITED', version: 7 };

describe('welcome step (AC-5.6, Q11)', () => {
  it('shows the name and the privacy note', async () => {
    await renderApp(<WelcomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(invited) }).fetch });
    expect((await screen.findByTestId('name-input')).props.value).toBe('Asha Patil');
    expect(screen.getByTestId('privacy-note')).toBeTruthy();
    expect(screen.getByText(/seen by your society/)).toBeTruthy();
  });

  it('saves the corrected name with the version of the membership', async () => {
    const server = fakeServer({
      'GET /api/v1/me': () => json(invited),
      [ACTIVATION]: () => json({ ...invited, status: 'ACTIVE' }),
    });
    await renderApp(<WelcomeScreen />, { fetch: server.fetch });
    await act(async () => fireEvent.changeText(await screen.findByTestId('name-input'), 'Asha R. Patil'));
    await act(async () => fireEvent.press(screen.getByTestId('continue')));
    await waitFor(() => expect(server.count(ACTIVATION)).toBe(1));
    expect(server.calls.find((c) => c.key === ACTIVATION)?.body).toEqual({
      name: 'Asha R. Patil',
      language: 'en',
      version: 7,
    });
  });

  it('an empty name shows an error on the field and saves nothing (AC-7.5)', async () => {
    const server = fakeServer({ 'GET /api/v1/me': () => json(invited), [ACTIVATION]: () => json(ME) });
    await renderApp(<WelcomeScreen />, { fetch: server.fetch });
    await act(async () => fireEvent.changeText(await screen.findByTestId('name-input'), ''));
    await act(async () => fireEvent.press(screen.getByTestId('continue')));
    expect(await screen.findByText('This field is required')).toBeTruthy();
    expect(server.count(ACTIVATION)).toBe(0);
  });
});
