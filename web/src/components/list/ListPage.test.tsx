import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { renderApp } from '@/test/renderApp';
import { ListPage } from './ListPage';

const base = {
  title: 'Flats',
  columns: [{ key: 'n', header: 'Name', cell: (r: { id: string }) => r.id }],
  rowKey: (r: { id: string }) => r.id,
  data: undefined,
  isPending: false,
  onRetry: vi.fn(),
  page: 0,
  size: 20,
  onPage: vi.fn(),
  hasFilters: false,
  onClearFilters: vi.fn(),
  emptyText: 'No flats',
  noMatchText: 'No flat matches',
};

describe('ListPage load failure text (BUG-6)', () => {
  it('says what the screen that uses it says, not the text of another list', () => {
    renderApp(<ListPage {...base} error={new Error('boom')} loadFailedText="The flats could not be loaded." />, {
      fetch: (() => Promise.reject(new Error('no network'))) as unknown as typeof fetch,
    });
    expect(screen.getByText('The flats could not be loaded.')).toBeInTheDocument();
    expect(screen.queryByText(/people/i)).toBeNull();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});
