import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { PersonScreen } from './PersonScreen';

const ID = '00000000-0000-4000-8000-000000000777';
const ALL = [
  'PROFILE_OWN',
  'SESSION_OWN',
  'PEOPLE_VIEW',
  'PEOPLE_VIEW_MOBILE',
  'PEOPLE_INVITE',
  'PEOPLE_EDIT',
  'PEOPLE_DEACTIVATE',
];
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'] };
const person = (extra: Record<string, unknown> = {}) => ({
  id: ID,
  name: 'Eva Menon',
  maskedMobile: '+91 ******4321',
  mobile: '+919876544321',
  flatLabels: ['C-3'],
  residences: [] as unknown[],
  roles: ['OWNER'],
  status: 'ACTIVE',
  invitedAt: '2026-12-01T05:00:00Z',
  invitedByName: 'Asha Patil',
  self: false,
  version: 4,
  ...extra,
});
const admin = { ...ME, permissions: ALL };

function setup(me: unknown, p: Record<string, unknown>, routes: Record<string, (r: Request) => Response> = {}) {
  return fakeServer({ 'GET /api/v1/me': () => json(me), [`GET /api/v1/people/${ID}`]: () => json(p), ...routes });
}
const body = (s: ReturnType<typeof setup>, key: string) => s.calls.find((c) => c.key === key)?.body;

describe('person screen (S-7)', () => {
  it('shows the details; a viewer without the number right sees it masked and no buttons', async () => {
    const s = setup(viewer, person({ mobile: undefined }));
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('person-name')).toHaveTextContent('Eva Menon');
    expect(screen.getByTestId('person-mobile')).toHaveTextContent('+91 ******4321');
    expect(screen.getByText(/shown to the Society Admin and the Treasurer only/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument();
    expect(screen.getAllByText('Never', { selector: 'dd' })).toHaveLength(2);
  });

  it('shows "not found" for a person of another society', async () => {
    const s = setup(viewer, {}, { [`GET /api/v1/people/${ID}`]: () => problem(404, 'NOT_FOUND') });
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This person could not be loaded.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to the list' })).toHaveAttribute('href', '/people');
  });

  it('deactivates after a confirmation (AC-6.3), with the version that was shown (AC-6.7)', async () => {
    const s = setup(admin, person(), {
      [`POST /api/v1/people/${ID}/deactivate`]: () => json(person({ status: 'DEACTIVATED', version: 5 })),
    });
    const user = userEvent.setup();
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Deactivate' }));
    expect(await screen.findByRole('alertdialog')).toHaveTextContent('Deactivate Eva Menon?');
    expect(s.count(`POST /api/v1/people/${ID}/deactivate`)).toBe(0);
    await user.click(screen.getByRole('alertdialog').querySelector('button:last-of-type') as HTMLElement);
    expect(await screen.findByText('Deactivated')).toBeInTheDocument();
    expect(body(s, `POST /api/v1/people/${ID}/deactivate`)).toEqual({ version: 4 });
    expect(await screen.findByRole('button', { name: 'Reactivate' })).toBeInTheDocument();
  });

  it('B-089 (AC-B089.7): a Society Admin finds these actions and none that frees a number', async () => {
    const s = setup({ ...admin, permissions: [...ALL, 'PEOPLE_LOGIN_EMAIL'] }, person());
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await screen.findByRole('button', { name: 'Deactivate' });
    const actions = screen.getAllByRole('button').map((b) => b.textContent);
    expect(actions).toEqual(['Edit', 'Change mobile number', 'Change e-mail address', 'Deactivate']);
  });

  it('offers no deactivate and no change of number for myself (AC-6.5)', async () => {
    const s = setup(admin, person({ self: true }));
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await screen.findByText('This is you');
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Change mobile number' })).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Edit' }));
    expect(screen.getByRole('checkbox', { name: 'Treasurer' })).toBeDisabled();
  });

  it('renews and cancels an invite; a cancel returns to the list (AC-5.7, 5.8)', async () => {
    const s = setup(admin, person({ status: 'INVITE_EXPIRED', inviteValidUntil: '2026-11-30T05:00:00Z' }), {
      [`POST /api/v1/people/${ID}/invite/renew`]: () => json(person({ status: 'INVITED', version: 5 })),
      [`POST /api/v1/people/${ID}/invite/cancel`]: () => new Response(null, { status: 204 }),
    });
    const user = userEvent.setup();
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Renew invite' }));
    await user.click((await screen.findByRole('alertdialog')).querySelector('button:last-of-type') as HTMLElement);
    await waitFor(() => expect(s.count(`POST /api/v1/people/${ID}/invite/renew`)).toBe(1));
    await user.click(await screen.findByRole('button', { name: 'Cancel invite' }));
    await user.click((await screen.findByRole('alertdialog')).querySelector('button:last-of-type') as HTMLElement);
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/people'));
    expect(body(s, `POST /api/v1/people/${ID}/invite/cancel`)).toEqual({ version: 5 });
  });

  it('edits name and committee roles with the version, the resident role stays, and shows the stale message when somebody else changed it first (AC-6.2, 6.7)', async () => {
    let stale = true;
    const s = setup(admin, person(), {
      [`PUT /api/v1/people/${ID}`]: () =>
        stale ? problem(409, 'CONCURRENT_MODIFICATION') : json(person({ name: 'Eva M.', version: 5 })),
    });
    const user = userEvent.setup();
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Edit' }));
    const name = screen.getByLabelText('Name');
    await user.clear(name);
    await user.type(name, 'Eva M.');
    await user.click(screen.getByRole('checkbox', { name: 'Treasurer' }));
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Someone changed this. Please reload and try again.')).toBeInTheDocument();
    expect(body(s, `PUT /api/v1/people/${ID}`)).toEqual({
      name: 'Eva M.',
      roles: ['TREASURER'],
      version: 4,
    });
    stale = false;
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(screen.queryByRole('form', { name: 'Edit this person' })).not.toBeInTheDocument());
    expect(await screen.findByTestId('person-name')).toHaveTextContent('Eva M.');
  });

  it('shows the flats of the person, current and past, and offers committee roles only in the edit form (F-003 AC-8.4, AC-10.6)', async () => {
    const residences = [
      { flatId: 'f1', label: 'C-3', relation: 'OWNER', household: 'OWNER', movedInOn: '2020-01-05', current: true },
      {
        flatId: 'f2',
        label: 'B-2',
        relation: 'TENANT',
        household: 'TENANT',
        movedInBefore: '2026-12-12',
        movedOutOn: '2024-03-01',
        current: false,
      },
    ];
    const s = setup(admin, person({ residences }));
    const user = userEvent.setup();
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    const list = await screen.findByTestId('person-residences');
    expect(within(list).getByRole('link', { name: 'C-3' })).toHaveAttribute('href', '/flats/f1');
    expect(list).toHaveTextContent('05-Jan-2020 · Current');
    expect(list).toHaveTextContent('before 12-Dec-2026 · Moved out 01-Mar-2024');
    await user.click(screen.getByRole('button', { name: 'Edit' }));
    expect(screen.queryByRole('checkbox', { name: 'Tenant' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Flat')).not.toBeInTheDocument();
    expect(
      screen.getByText('Owner, tenant and family roles come from the flat links and change there.'),
    ).toBeInTheDocument();
  });

  it('shows "Not linked" with the old text for a resident who is not linked yet (AC-10.3)', async () => {
    const s = setup(admin, person({ flatLabels: [], legacyFlatLabel: 'Z 9' }));
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('person-flats')).toHaveTextContent('Not linked: Z 9');
  });

  it('changes the number after a confirmation; a bad number is refused first; a taken number shows the server message (AC-6.6)', async () => {
    let taken = true;
    const s = setup(admin, person(), {
      [`PUT /api/v1/people/${ID}/mobile`]: () =>
        taken ? problem(409, 'MOBILE_NOT_AVAILABLE') : json(person({ mobile: '+919000000009', version: 5 })),
    });
    const user = userEvent.setup();
    renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Change mobile number' }));
    await user.type(screen.getByLabelText('Mobile number'), '123');
    await user.click(screen.getByRole('button', { name: 'Change number' }));
    expect(await screen.findByText(/Enter a valid Indian mobile number/)).toBeInTheDocument();
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    const input = screen.getByLabelText('Mobile number');
    await user.clear(input);
    await user.type(input, '9000000009');
    await user.click(screen.getByRole('button', { name: 'Change number' }));
    await user.click((await screen.findByRole('alertdialog')).querySelector('button:last-of-type') as HTMLElement);
    expect(await screen.findByText('This mobile number cannot be used here.')).toBeInTheDocument();
    expect(body(s, `PUT /api/v1/people/${ID}/mobile`)).toEqual({ mobile: '+919000000009', version: 4 });
    taken = false;
    await user.click(screen.getByRole('button', { name: 'Change number' }));
    await user.click((await screen.findByRole('alertdialog')).querySelector('button:last-of-type') as HTMLElement);
    await waitFor(() => expect(screen.getByTestId('person-mobile')).toHaveTextContent('+919000000009'));
  });
});
