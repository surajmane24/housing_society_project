import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { BillRunScreen } from './BillRunScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };

describe('one bill run (S-23)', () => {
  it('shows the numbers, the skipped flats and the link to the bills of the month', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bill-runs/r1': () =>
        json({
          id: 'r1',
          month: '2026-12',
          trigger: 'SYSTEM',
          status: 'DONE',
          billsMade: 3,
          flatsSkipped: 1,
          flatsAlreadyBilled: 0,
          total: '9000.00',
          startedAt: '2026-12-05T04:00:00Z',
          finishedAt: '2026-12-05T04:00:02Z',
          skipped: [{ flatId: 'f3', label: 'BL-G01', reason: 'NOTHING_TO_CHARGE' }],
        }),
    });
    renderApp(<BillRunScreen id="r1" />, { fetch: s.fetch });
    expect(await screen.findByRole('heading', { name: 'Bill run of December 2026' })).toBeInTheDocument();
    expect(screen.getByText('System')).toBeInTheDocument();
    expect(screen.getByText('₹9,000.00')).toBeInTheDocument();
    expect(screen.getByText('BL-G01: Nothing to charge')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Bills of this month' })).toHaveAttribute('href', '/bills?month=2026-12');
  });

  it('says so when the run does not exist', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bill-runs/x': () => problem(404, 'NOT_FOUND'),
    });
    renderApp(<BillRunScreen id="x" />, { fetch: s.fetch });
    expect(await screen.findByText('This bill run does not exist.')).toBeInTheDocument();
  });
});
