import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { FlatPicker, type PickedFlat } from './FlatPicker';

const flat = (id: string, label: string) => ({ id, label, wingId: 'w1' });
const page = (items: unknown[]) => ({ items, page: 0, size: 50, totalItems: items.length });
const wing = { id: 'w1', code: 'BL', name: 'Block', version: 1, flatCount: 2 };

function Harness({
  withUnits = false,
  single = false,
  seen,
}: {
  withUnits?: boolean;
  single?: boolean;
  seen: { value: PickedFlat[] };
}) {
  const [value, setValue] = useState<PickedFlat[]>([]);
  seen.value = value;
  return <FlatPicker value={value} onChange={setValue} withUnits={withUnits} single={single} />;
}

describe('FlatPicker', () => {
  const routes = (calls: string[]) => ({
    'GET /api/v1/me': () => json(ME),
    'GET /api/v1/wings': () => json({ items: [wing], page: 0, size: 100, totalItems: 1 }),
    'GET /api/v1/flats': (r: Request) => {
      calls.push(new URL(r.url).search);
      return json(page([flat('f1', 'BL-101'), flat('f2', 'BL-102')]));
    },
  });

  it('picks and unpicks flats; Per unit gives a new flat 1 unit', async () => {
    const seen = { value: [] as PickedFlat[] };
    const s = fakeServer(routes([]));
    renderApp(<Harness withUnits seen={seen} />, { fetch: s.fetch });
    await userEvent.click(await screen.findByLabelText('Choose BL-101'));
    expect(seen.value).toEqual([{ flatId: 'f1', label: 'BL-101', units: 1 }]);
    expect(screen.getByText('1 chosen')).toBeInTheDocument();
    await userEvent.click(screen.getByLabelText('Choose BL-101'));
    expect(seen.value).toEqual([]);
  });

  it('"single": one flat at a time, the next choice takes the place of the first', async () => {
    const seen = { value: [] as PickedFlat[] };
    const s = fakeServer(routes([]));
    renderApp(<Harness single seen={seen} />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('radio', { name: 'Choose BL-101' }));
    await userEvent.click(screen.getByRole('radio', { name: 'Choose BL-102' }));
    expect(seen.value.map((f) => f.flatId)).toEqual(['f2']);
    expect(screen.getByRole('radio', { name: 'Choose BL-101' })).not.toBeChecked();
    expect(screen.queryByRole('checkbox')).toBeNull();
  });

  it('asks the server for the search text and the wing', async () => {
    const calls: string[] = [];
    const s = fakeServer(routes(calls));
    renderApp(<Harness seen={{ value: [] }} />, { fetch: s.fetch });
    await screen.findByLabelText('Choose BL-101');
    await userEvent.type(screen.getByLabelText('Search flats'), '101');
    await waitFor(() => expect(calls.some((c) => c.includes('search=101'))).toBe(true));
    await userEvent.selectOptions(screen.getByLabelText('Wing'), 'w1');
    await waitFor(() => expect(calls.some((c) => c.includes('wingId=w1'))).toBe(true));
  });
});
