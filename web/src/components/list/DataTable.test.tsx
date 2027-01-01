import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderApp } from '@/test/renderApp';
import { DataTable, type Column } from './DataTable';

const fetchStub = (() => Promise.reject(new Error('no network'))) as unknown as typeof fetch;

interface Row {
  id: string;
  name: string;
  number: string;
  roles: string;
}
const LONG = 'Subramaniam'.repeat(9) + 'X'; // 100 characters without a space
const rows: Row[] = [{ id: '1', name: LONG, number: '+91 ******1201', roles: 'Owner' }];

const columns = (extra: Partial<Column<Row>> = {}): Column<Row>[] => [
  { key: 'name', header: 'Name', cell: (r) => r.name },
  { key: 'number', header: 'Mobile', stackOnSmall: true, cell: (r) => r.number, ...extra },
  { key: 'roles', header: 'Roles', hideOnSmall: true, cell: (r) => r.roles },
];

describe('a column of a few words (B-087)', () => {
  it('ends a line between two words, never inside one', () => {
    renderApp(
      <DataTable
        columns={[
          { key: 'a', header: 'A', cell: () => 'name' },
          { key: 'b', header: 'B', wrap: 'words', cell: () => 'आंशिक भुगतान' },
        ]}
        rows={[{ id: '1' }]}
        rowKey={(r) => r.id}
      />,
      { fetch: fetchStub },
    );
    expect(screen.getByText('name').className).toContain('overflow-wrap:anywhere');
    expect(screen.getByText('आंशिक भुगतान').className).not.toMatch(/overflow-wrap|nowrap/);
  });
});

describe('DataTable on small screens (BUG-6, BUG-7)', () => {
  it('lets a long name wrap inside its cell instead of widening the page', () => {
    renderApp(<DataTable columns={columns()} rows={rows} rowKey={(r) => r.id} />, { fetch: fetchStub });
    const cell = screen.getByText(LONG).closest('td')!;
    expect(cell.className).toContain('[overflow-wrap:anywhere]');
    expect(cell.className).toContain('min-w-0');
  });

  it('keeps a short value in one piece with wrap nowrap (F-003/BUG-1)', () => {
    renderApp(<DataTable columns={columns({ wrap: 'nowrap' })} rows={rows} rowKey={(r) => r.id} />, {
      fetch: fetchStub,
    });
    const cell = within(screen.getAllByRole('row')[1]!).getAllByRole('cell')[1]!;
    expect(cell.className).toContain('whitespace-nowrap');
    expect(cell.className).not.toContain('[overflow-wrap:anywhere]');
  });

  it('shows the header before a stacked value with stackLabel (F-003/BUG-3)', () => {
    renderApp(<DataTable columns={columns({ stackLabel: true })} rows={rows} rowKey={(r) => r.id} />, {
      fetch: fetchStub,
    });
    expect(document.querySelector('[data-stacked="number"]')).toHaveTextContent('Mobile: +91 ******1201');
  });

  it('shows a stacked column as a second line in the first cell and hides its own column on small screens', () => {
    renderApp(<DataTable columns={columns()} rows={rows} rowKey={(r) => r.id} />, { fetch: fetchStub });
    const [first, second] = within(screen.getAllByRole('row')[1]!).getAllByRole('cell');
    const stacked = within(first!).getByText('+91 ******1201');
    expect(stacked.className).toContain('sm:hidden');
    expect(second!.className).toContain('hidden sm:table-cell');
    expect(within(second!).getByText('+91 ******1201')).toBeInTheDocument(); // still its own column on wide screens
    expect(screen.getByRole('columnheader', { name: 'Mobile' }).className).toContain('hidden sm:table-cell');
  });

  it('a column that is only hidden on small screens leaves nothing behind in the first cell', () => {
    renderApp(
      <DataTable columns={columns({ stackOnSmall: false, hideOnSmall: true })} rows={rows} rowKey={(r) => r.id} />,
      {
        fetch: fetchStub,
      },
    );
    const first = within(screen.getAllByRole('row')[1]!).getAllByRole('cell')[0]!;
    expect(within(first).queryByText('+91 ******1201')).toBeNull();
  });
});

describe('a stacked line on a phone (B-129)', () => {
  const draw = (extra: Partial<Column<Row>>) => {
    renderApp(<DataTable columns={columns(extra)} rows={rows} rowKey={(r) => r.id} />, { fetch: fetchStub });
    return document.querySelector('[data-stacked="number"]');
  };

  it('keeps an amount or a date in one piece, as its column does', () => {
    const line = draw({ wrap: 'nowrap', stackLabel: true, cell: () => '14-Jan-2027' })!;
    expect(within(line as HTMLElement).getByText('14-Jan-2027').className).toBe('whitespace-nowrap');
    expect(line.className).toContain('whitespace-normal'); // the heading before it may still break
  });

  it('breaks a state between two words only', () => {
    expect(draw({ wrap: 'words', cell: () => 'आंशिक भुगतान' })!.className).not.toContain('anywhere');
  });

  it('has no line for a value that is not there', () => {
    expect(draw({ stackLabel: true, cell: () => null })).toBeNull();
  });
});
