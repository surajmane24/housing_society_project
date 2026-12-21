import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { BillPreviewPanel } from './BillPreviewPanel';

const server = () => fakeServer({ 'GET /api/v1/me': () => json(ME) });

describe('late fee in the preview (F-005 AC-11.8)', () => {
  const preview = {
    month: '2027-01',
    flatsToBill: 2,
    flatsAlreadyBilled: 0,
    flatsSkipped: 0,
    grandTotal: '7693.92',
    lateFeeFlats: 1,
    lateFeeTotal: '18.92',
    heads: [],
    problems: [],
    flats: [
      { flatId: 'f1', label: 'A-1', billedTo: ['Asha'], total: '3856.42', lateFee: '18.92' },
      { flatId: 'f2', label: 'A-2', billedTo: ['Ravi'], total: '3837.50' },
    ],
  };

  it('shows the number of flats with a late fee, their total, and the fee of each flat', () => {
    renderApp(<BillPreviewPanel preview={preview} canGenerate busy={false} onGenerate={() => undefined} />, {
      fetch: server().fetch,
    });
    expect(screen.getByText('1 flats with a late fee')).toBeInTheDocument();
    expect(screen.getByText('Late fees: ₹18.92')).toBeInTheDocument();
    expect(screen.getByText('Late fee ₹18.92')).toBeInTheDocument();
    expect(screen.getAllByText(/^Late fee ₹/)).toHaveLength(1);
  });

  it('shows nothing about late fees when none is charged', () => {
    renderApp(
      <BillPreviewPanel
        preview={{ ...preview, lateFeeFlats: 0, lateFeeTotal: '0.00' }}
        canGenerate
        busy={false}
        onGenerate={() => undefined}
      />,
      { fetch: server().fetch },
    );
    expect(screen.queryByText(/with a late fee/)).not.toBeInTheDocument();
  });
});
