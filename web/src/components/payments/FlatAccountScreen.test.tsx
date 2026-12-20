import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { account } from './paymentTestData';
import { FlatAccountScreen } from './FlatAccountScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };

describe('flat account (S-28; AC-6.1, 6.4)', () => {
  it('shows the totals, the oldest due and the open dues with the overdue ones marked', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('total-dues')).toHaveTextContent('₹2,337.50');
    expect(screen.getByTestId('advance')).toHaveTextContent('₹0.00');
    expect(screen.getByText(/01-Dec-2026 \(19 days overdue\)/)).toBeInTheDocument();
    expect(screen.getByTestId('open-dues')).toHaveTextContent('2026-27/000001');
    expect(screen.getByText('Overdue', { selector: 'span' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Record payment' })).toHaveAttribute('href', '/dues/f1/pay');
  });

  it('names the opening dues by their date and shows "No dues" for a clear flat; a viewer cannot record', async () => {
    const opening = account({
      dues: [
        { kind: 'OPENING', duesBefore: '2026-12-01', dueDate: '2026-11-30', outstanding: '800.00', overdue: true },
      ],
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flat-accounts/f1': () => json(opening),
      'GET /api/v1/flat-accounts/f2': () => json(account({ dues: [], totalDues: '0.00', daysOverdue: 0 })),
    });
    const first = renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByText('Dues before 01-Dec-2026')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Record payment' })).not.toBeInTheDocument();
    first.unmount();
    renderApp(<FlatAccountScreen flatId="f2" />, { fetch: s.fetch });
    expect(await screen.findByText('No dues.')).toBeInTheDocument();
  });
});
