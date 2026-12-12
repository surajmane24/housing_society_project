import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { WelcomeScreen } from './WelcomeScreen';

const ACTIVATION = 'POST /api/v1/me/activation';
const invited = { ...ME, status: 'INVITED', version: 7 };

describe('welcome step (AC-5.6, Q11)', () => {
  it('shows the name, the language and the privacy note', async () => {
    const server = fakeServer({ 'GET /api/v1/me': () => json(invited) });
    renderApp(<WelcomeScreen />, { fetch: server.fetch });
    expect(await screen.findByLabelText('Your name')).toHaveValue('Asha Patil');
    expect(screen.getByTestId('privacy-note')).toHaveTextContent('seen by your society');
  });

  it('saves the corrected name with the version of the membership', async () => {
    const server = fakeServer({
      'GET /api/v1/me': () => json(invited),
      [ACTIVATION]: () => json({ ...invited, name: 'Asha R. Patil', status: 'ACTIVE' }),
    });
    const user = userEvent.setup();
    renderApp(<WelcomeScreen />, { fetch: server.fetch });
    const name = await screen.findByLabelText('Your name');
    await user.clear(name);
    await user.type(name, 'Asha R. Patil');
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    await waitFor(() => expect(server.count(ACTIVATION)).toBe(1));
    expect(server.calls.find((c) => c.key === ACTIVATION)?.body).toEqual({
      name: 'Asha R. Patil',
      language: 'en',
      version: 7,
    });
  });

  it('an empty name shows an error on the field and saves nothing (AC-7.5)', async () => {
    const server = fakeServer({ 'GET /api/v1/me': () => json(invited), [ACTIVATION]: () => json(ME) });
    const user = userEvent.setup();
    renderApp(<WelcomeScreen />, { fetch: server.fetch });
    await user.clear(await screen.findByLabelText('Your name'));
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    expect(server.count(ACTIVATION)).toBe(0);
  });
});
