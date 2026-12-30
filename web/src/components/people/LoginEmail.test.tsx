import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { WelcomeScreen } from '@/components/auth/WelcomeScreen';
import { HomeScreen } from '@/components/home/HomeScreen';
import { MyFlatScreen } from '@/components/households/MyFlatScreen';
import { ProfileScreen } from '@/components/profile/ProfileScreen';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { PeopleListScreen } from './PeopleListScreen';
import { PersonScreen } from './PersonScreen';

/** F-025 slice C: what the screens say about the address where the login codes go. */
const noEmail = { ...ME, email: undefined };
const WARNING = 'You have no e-mail address. After logging out you cannot log in again until your committee adds one.';
const admin = { ...ME, permissions: ['PROFILE_OWN', 'PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL'] };
const treasurer = { ...ME, permissions: ['PROFILE_OWN', 'PEOPLE_VIEW'] };
const person = (id: string, emailState: string, extra: object = {}) => ({
  id,
  name: `Person ${id}`,
  maskedMobile: '+91 ******1201',
  flatLabels: [],
  residences: [],
  roles: ['TREASURER'],
  status: 'ACTIVE',
  invitedAt: '2026-12-01T05:00:00Z',
  self: false,
  version: 1,
  emailState,
  ...extra,
});

describe('home and log out without an address (AC-7.2, 7.3)', () => {
  it('shows a notice that has no close button, and nothing to a person with an address', async () => {
    const view = renderApp(<HomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(noEmail) }).fetch });
    const notice = await screen.findByTestId('no-email-notice');
    expect(notice).toHaveTextContent('Add your e-mail address. Without it you cannot log in again.');
    expect(within(notice).getByRole('link', { name: 'Change e-mail address' })).toHaveAttribute(
      'href',
      '/profile/email',
    );
    expect(within(notice).queryByRole('button')).not.toBeInTheDocument();
    view.unmount();
    renderApp(<HomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(ME) }).fetch });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('no-email-notice')).not.toBeInTheDocument();
  });

  it.each([
    ['Log out', 'POST /api/v1/auth/logout'],
    ['Log out of all devices', 'POST /api/v1/auth/logout-all'],
  ])('"%s" asks first and Cancel keeps the person logged in', async (label, call) => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(noEmail), [call]: () => new Response(null, { status: 204 }) });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: s.fetch, start: true });
    await user.click(await screen.findByRole('button', { name: label }));
    expect(await screen.findByText(WARNING)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(s.count(call)).toBe(0);
  });
});

describe('people (AC-7.5, 9.2)', () => {
  const list = [person('1', 'CONFIRMED'), person('2', 'NOT_CONFIRMED'), person('3', 'MISSING')];
  const urls: string[] = [];
  const server = (me: object, cannotLogIn = 2) =>
    fakeServer({
      'GET /api/v1/me': () => json(me),
      'GET /api/v1/people': (r) => {
        urls.push(r.url);
        return json({ items: list, page: 0, size: 20, totalItems: 3 });
      },
      'GET /api/v1/people/email-summary': () => json({ cannotLogIn }),
    });

  it('the list has the state of each person, the filter and, for the Society Admin, the number', async () => {
    const s = server(admin);
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    const rows = await screen.findAllByRole('row');
    expect(screen.getByRole('columnheader', { name: 'E-mail' })).toBeInTheDocument();
    ['Yes', 'Not confirmed', 'Missing'].forEach((text, i) =>
      expect(within(rows[i + 1]!).getAllByText(text).length).toBeGreaterThan(0),
    );
    expect(rows[1]!.querySelector('[data-stacked="email"]')).toHaveTextContent('E-mail: Yes'); // the phone view
    expect(await screen.findByTestId('cannot-log-in')).toHaveTextContent(
      '2 people cannot log in: no e-mail address, or one that cannot be used',
    );
    await user.selectOptions(screen.getByLabelText('E-mail address'), 'No e-mail address');
    await waitFor(() => expect(urls.some((u) => u.includes('emailState=MISSING'))).toBe(true));
  });

  it('for one person the text is in the singular (B-098)', async () => {
    renderApp(<PeopleListScreen />, { fetch: server(admin, 1).fetch });
    expect(await screen.findByTestId('cannot-log-in')).toHaveTextContent(
      '1 person cannot log in: no e-mail address, or one that cannot be used',
    );
  });

  it('nobody else asks for the number, and 0 shows nothing', async () => {
    const s = server(treasurer);
    const view = renderApp(<PeopleListScreen />, { fetch: s.fetch });
    await screen.findAllByRole('row');
    expect(s.count('GET /api/v1/people/email-summary')).toBe(0);
    view.unmount();
    const none = server(admin, 0);
    renderApp(<PeopleListScreen />, { fetch: none.fetch });
    await screen.findAllByRole('row');
    await waitFor(() => expect(none.count('GET /api/v1/people/email-summary')).toBe(1));
    expect(screen.queryByTestId('cannot-log-in')).not.toBeInTheDocument();
  });

  it('the details show the full address with its state to the Society Admin, else the state only', async () => {
    const one = (p: object) =>
      fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/people/9': () => json(p) }).fetch;
    const view = renderApp(<PersonScreen id="9" />, {
      fetch: one(person('9', 'CONFIRMED', { email: 'nine@example.in' })),
    });
    expect(await screen.findByTestId('person-email')).toHaveTextContent('nine@example.inYes');
    view.unmount();
    renderApp(<PersonScreen id="9" />, { fetch: one(person('9', 'NOT_CONFIRMED')) });
    expect((await screen.findByTestId('person-email')).textContent).toBe('Not confirmed');
  });
});

describe('who can read a mailbox (AC-11.8, E-4)', () => {
  it('the welcome step shows my address and says who can log in with it', async () => {
    renderApp(<WelcomeScreen />, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json({ ...ME, status: 'INVITED' }) }).fetch,
    });
    const box = await screen.findByTestId('welcome-email');
    expect(box).toHaveTextContent('asha@example.com');
    expect(box).toHaveTextContent('Everyone who can read this mailbox can log in as you.');
  });

  it('the family form of a resident says it about the new person', async () => {
    const flat = {
      flatId: 'f1',
      label: 'A-1',
      wingName: null,
      floor: 1,
      type: 'TWO_BHK',
      area: '850.00',
      areaBasis: 'CARPET',
      myLinkId: 'l1',
      myRelation: 'OWNER',
      myHousehold: 'OWNER',
      primary: true,
      head: true,
      household: [],
    };
    renderApp(<MyFlatScreen />, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json(ME), 'GET /api/v1/my-flats': () => json([flat]) }).fetch,
    });
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Add family member' }));
    expect(screen.getByLabelText('E-mail address')).toHaveAttribute('type', 'email');
    expect(screen.getByText(/Everyone who can read this mailbox can log in as this person\./)).toBeInTheDocument();
  });
});
