import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { OpeningBalancesScreen } from './OpeningBalancesScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'DUES_VIEW', 'PAYMENTS_MANAGE'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'DUES_VIEW'] };
const rows = Array.from({ length: 120 }, (_, i) => ({
  flatId: `f${i + 1}`,
  flatLabel: `A-${i + 1}`,
  wingId: i < 60 ? 'wA' : 'wB',
  primaryOwnerName: `Owner ${i + 1}`,
  ...(i === 0 ? { owes: '1500.00', version: 123 } : {}),
}));

function server(put?: (body: unknown) => Response, me = admin) {
  return fakeServer({
    'GET /api/v1/me': () => json(me),
    'GET /api/v1/wings': () =>
      json({
        items: [
          { id: 'wA', code: 'A' },
          { id: 'wB', code: 'B' },
        ],
        page: 0,
        size: 100,
        totalItems: 2,
      }),
    'GET /api/v1/opening-balances': () => json({ asOn: '2026-11-30', setupVersion: 2, rows }),
    'PUT /api/v1/opening-balances': async (req: Request) =>
      put ? put(await req.json()) : json({ asOn: '2026-11-30', rows }),
  });
}

describe('opening balances (S-32; F-005 US-8)', () => {
  it('lists the flats 50 to a page', async () => {
    renderApp(<OpeningBalancesScreen />, { fetch: server().fetch });
    expect(await screen.findByLabelText('Owes (rupees) A-1')).toHaveValue('1500.00');
    expect(screen.getByTestId('opening-page')).toHaveTextContent('Page 1 of 3');
    expect(screen.queryByLabelText('Owes (rupees) A-51')).not.toBeInTheDocument();
  });

  it('keeps what was typed on two pages and saves both together, only the changed flats', async () => {
    let sent: { rows: { flatId: string; owes?: string; advance?: string; version?: number }[] } | null = null;
    const s = server((body) => {
      sent = body as typeof sent;
      return json({ asOn: '2026-11-30', setupVersion: 3, rows });
    });
    renderApp(<OpeningBalancesScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Owes (rupees) A-2'), '200.00');
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.type(screen.getByLabelText('Advance (rupees) A-51'), '75.50');
    await userEvent.click(screen.getByRole('button', { name: 'Previous' }));
    expect(screen.getByLabelText('Owes (rupees) A-2')).toHaveValue('200.00');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Opening balances saved/)).toBeInTheDocument();
    expect(sent).toMatchObject({ asOn: '2026-11-30', setupVersion: 2 });
    expect(sent!.rows).toEqual([
      { flatId: 'f2', owes: '200.00' },
      { flatId: 'f51', advance: '75.50' },
    ]);
  });

  it('has a wing filter next to the search (AC-8.1), and keeps what was typed while it narrows the list', async () => {
    renderApp(<OpeningBalancesScreen />, { fetch: server().fetch });
    await userEvent.type(await screen.findByLabelText('Owes (rupees) A-2'), '9');
    await screen.findByRole('option', { name: 'B' });
    await userEvent.selectOptions(screen.getByLabelText('Wing'), 'wB');
    expect(screen.queryByLabelText('Owes (rupees) A-2')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Owes (rupees) A-61')).toBeInTheDocument();
    expect(screen.getByTestId('opening-page')).toHaveTextContent('Page 1 of 2');
    await userEvent.selectOptions(screen.getByLabelText('Wing'), '');
    expect(screen.getByLabelText('Owes (rupees) A-2')).toHaveValue('9');
  });

  it('keeps the typed value while the search narrows the list', async () => {
    renderApp(<OpeningBalancesScreen />, { fetch: server().fetch });
    await userEvent.type(await screen.findByLabelText('Owes (rupees) A-2'), '9');
    await userEvent.type(screen.getByLabelText('Search'), 'A-3');
    expect(screen.queryByLabelText('Owes (rupees) A-2')).not.toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Search'));
    expect(screen.getByLabelText('Owes (rupees) A-2')).toHaveValue('9');
  });

  it('refuses dues and advance on one flat, and sends nothing', async () => {
    const s = server();
    renderApp(<OpeningBalancesScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Owes (rupees) A-2'), '5');
    await userEvent.type(screen.getByLabelText('Advance (rupees) A-2'), '6');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Enter dues or advance, not both')).toBeInTheDocument();
    const puts = (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls.filter(
      ([r]) => r.method === 'PUT',
    );
    expect(puts).toHaveLength(0);
  });

  it('shows the refusal of the server on its row', async () => {
    const s = server(() =>
      json(
        {
          type: 'about:blank',
          title: 'Validation failed',
          status: 400,
          code: 'VALIDATION_FAILED',
          fieldErrors: [{ field: 'rows[0].owes', message: 'Dues were paid by receipt R/2026-27/000001' }],
        },
        400,
      ),
    );
    renderApp(<OpeningBalancesScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Owes (rupees) A-2'), '5');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    const alert = await screen.findByText('Dues were paid by receipt R/2026-27/000001');
    expect(within(alert.closest('tr')!).getByLabelText('Owes (rupees) A-2')).toHaveAttribute('aria-invalid', 'true');
  });

  it('is read only without the right to record payments', async () => {
    renderApp(<OpeningBalancesScreen />, { fetch: server(undefined, viewer).fetch });
    expect(await screen.findByLabelText('Owes (rupees) A-1')).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument();
  });
});
