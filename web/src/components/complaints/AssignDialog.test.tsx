import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { AssignDialog } from './AssignDialog';
import { ALL, handled, HANDLER_URL, handler, PEOPLE } from './complaintTestData';

const ASSIGN = `PUT ${HANDLER_URL}/assignee`;
async function open(over: Parameters<typeof handled>[0] = {}, answer: () => Response = () => json(handled())) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(handler),
    [`GET ${ALL}/handlers`]: () => json([PEOPLE.asha, PEOPLE.vijay]),
    [ASSIGN]: answer,
  });
  renderApp(<AssignDialog complaint={handled(over)} />, { fetch: s.fetch });
  expect(s.count(`GET ${ALL}/handlers`)).toBe(0);
  await userEvent.click(screen.getByRole('button', { name: 'Assign' }));
  await waitFor(() => expect(screen.getByLabelText('Person')).toBeEnabled());
  return s;
}
const bodies = (s: Awaited<ReturnType<typeof open>>) => s.calls.filter((c) => c.key === ASSIGN).map((c) => c.body);
const dialog = () => within(screen.getByRole('alertdialog'));
const press = (name: string) => userEvent.click(dialog().getByRole('button', { name }));

describe('assign a complaint (F-009 US-7)', () => {
  it('offers the people the server names now and sends the state version (AC-7.1)', async () => {
    const s = await open();
    expect(
      dialog()
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual(['Choose a person', 'Asha Patil', 'Vijay Rao']);
    expect(dialog().queryByRole('button', { name: 'Unassign' })).toBeNull();
    await userEvent.selectOptions(screen.getByLabelText('Person'), 'Vijay Rao');
    await press('Assign');
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
    expect(bodies(s)).toEqual([{ stateVersion: 7, memberId: 'm-vijay' }]);
  });

  it('"Assign to me" needs no choice', async () => {
    const s = await open();
    await press('Assign to me');
    await waitFor(() => expect(bodies(s)).toEqual([{ stateVersion: 7, memberId: PEOPLE.asha.memberId }]));
  });

  it('without a choice it says so and sends nothing', async () => {
    const s = await open();
    await press('Assign');
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    expect(bodies(s)).toEqual([]);
  });

  it('can be taken back, also when the person is no handler any more (AC-7.2, 7.5)', async () => {
    const s = await open({ wasAssignedTo: 'Old Name' });
    await press('Unassign');
    await waitFor(() => expect(bodies(s)).toEqual([{ stateVersion: 7 }]));
  });

  it('the present assignee is no choice, and "Assign to me" is not there for him', async () => {
    await open({ assignee: PEOPLE.asha });
    expect(dialog().queryByRole('option', { name: 'Asha Patil' })).toBeNull();
    expect(dialog().queryByRole('button', { name: 'Assign to me' })).toBeNull();
    expect(dialog().getByRole('button', { name: 'Unassign' })).toBeInTheDocument();
  });

  it('another handler was faster: the choice stays, and nothing is sent again unseen (AC-7.6)', async () => {
    const s = await open({}, () => problem(409, 'COMPLAINT_CHANGED'));
    await userEvent.selectOptions(screen.getByLabelText('Person'), 'Vijay Rao');
    await press('Assign');
    expect(
      await screen.findByText('This complaint was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Person')).toHaveValue('m-vijay');
    for (const name of ['Assign', 'Assign to me']) expect(dialog().getByRole('button', { name })).toBeDisabled();
    expect(bodies(s)).toHaveLength(1);
  });

  it('is not there when the server does not allow it (AC-7.4)', () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(handler) });
    renderApp(<AssignDialog complaint={handled({ actions: {} })} />, { fetch: s.fetch });
    expect(screen.queryByRole('button')).toBeNull();
  });
});
