import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { WelcomeScreen } from '@/components/auth/WelcomeScreen';
import { HomeScreen } from '@/components/home/HomeScreen';
import { PeopleScreen } from '@/components/home/PeopleScreen';
import { MyFlatScreen } from '@/components/households/MyFlatScreen';
import { ProfileScreen } from '@/components/profile/ProfileScreen';
import { watchAlerts } from '@/test/alerts';
import { fakeServer, json, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { InviteScreen } from './InviteScreen';
import { PersonScreen } from './PersonScreen';

/** F-025 slice C on the phone: what the screens say about the address where the login codes go (the twin of the web test). */
const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, back: jest.fn(), replace: jest.fn() }) }));

const noEmail = { ...ME, email: undefined };
const WARNING = 'You have no e-mail address. After logging out you cannot log in again until your committee adds one.';
const admin = { ...ME, permissions: ['PROFILE_OWN', 'PEOPLE_VIEW', 'PEOPLE_INVITE', 'PEOPLE_LOGIN_EMAIL'] };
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
  it('shows a notice that cannot be closed, with the way to the address', async () => {
    await renderApp(<HomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(noEmail) }).fetch });
    expect(await screen.findByText('Add your e-mail address. Without it you cannot log in again.')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('no-email-add'));
    expect(mockPush).toHaveBeenCalledWith('/profile/email');
  });

  it('shows no notice to a person with an address', async () => {
    await renderApp(<HomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(ME) }).fetch });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('no-email-notice')).toBeNull();
  });

  it.each([
    ['logout', 'POST /api/v1/auth/logout'],
    ['logout-all', 'POST /api/v1/auth/logout-all'],
  ])('%s asks first', async (button, call) => {
    const alerts = watchAlerts();
    const s = fakeServer({ 'GET /api/v1/me': () => json(noEmail), [call]: () => new Response(null, { status: 204 }) });
    await renderApp(<ProfileScreen />, { fetch: s.fetch });
    await act(async () => fireEvent.press(await screen.findByTestId(button)));
    expect(alerts.alert.mock.calls.at(-1)![1]).toBe(WARNING);
    expect(s.count(call)).toBe(0);
  });
});

describe('people (AC-7.5, 9.2)', () => {
  it('the list has the state of each person, the number for the Society Admin and the filter', async () => {
    const urls: string[] = [];
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/people': (r) => {
        urls.push(r.url);
        return json({ items: [person('1', 'CONFIRMED'), person('3', 'MISSING')], page: 0, size: 20, totalItems: 2 });
      },
      'GET /api/v1/people/email-summary': () => json({ cannotLogIn: 1 }),
    });
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect((await screen.findByTestId('person-email-1')).props.children).toBe('E-mail: Yes');
    expect(screen.getByTestId('person-email-3').props.children).toBe('E-mail: Missing');
    expect(
      await screen.findByText('1 person cannot log in: no e-mail address, or one that cannot be used'),
    ).toBeTruthy();
    await fireEvent.press(screen.getByTestId('show-missing-email'));
    await waitFor(() => expect(urls.some((u) => u.includes('emailState=MISSING'))).toBe(true));
  });

  it('for two people the text is in the plural (B-098)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/people': () => json({ items: [person('1', 'CONFIRMED')], page: 0, size: 20, totalItems: 1 }),
      'GET /api/v1/people/email-summary': () => json({ cannotLogIn: 2 }),
    });
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect(
      await screen.findByText('2 people cannot log in: no e-mail address, or one that cannot be used'),
    ).toBeTruthy();
  });

  it('nobody else asks for the number', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(ME),
      'GET /api/v1/people': () => json({ items: [person('1', 'CONFIRMED')], page: 0, size: 20, totalItems: 1 }),
    });
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await screen.findByTestId('person-email-1');
    expect(s.count('GET /api/v1/people/email-summary')).toBe(0);
  });

  it.each([
    ['CONFIRMED', 'nine@example.in', 'nine@example.in\nYes'],
    ['NOT_CONFIRMED', undefined, 'Not confirmed'],
  ])('the details show the address only when the server gives it (%s)', async (state, email, shown) => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/people/9': () => json(person('9', state, { email })),
    });
    await renderApp(<PersonScreen id="9" />, { fetch: s.fetch });
    expect((await screen.findByTestId('person-email')).props.children).toBe(shown);
  });
});

describe('address fields and who can read a mailbox (AC-11.8, 15.5, E-4)', () => {
  it('the invite form opens the keyboard for e-mail addresses', async () => {
    await renderApp(<InviteScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(admin) }).fetch });
    const field = await screen.findByTestId('invite-email');
    expect(field.props.keyboardType).toBe('email-address');
    expect(field.props.autoCapitalize).toBe('none');
  });

  it('the welcome step shows my address and says who can log in with it', async () => {
    const me = { ...ME, status: 'INVITED' };
    await renderApp(<WelcomeScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(me) }).fetch });
    expect(await screen.findByText('asha@example.com')).toBeTruthy();
    expect(screen.getByText('Everyone who can read this mailbox can log in as you.')).toBeTruthy();
  });

  it('the family form of a resident says it about the new person', async () => {
    const flat = {
      flatId: 'f1',
      label: 'A-1',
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
    await renderApp(<MyFlatScreen />, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json(ME), 'GET /api/v1/my-flats': () => json([flat]) }).fetch,
    });
    await fireEvent.press(await screen.findByText('Add family member'));
    expect(screen.getByTestId('fam-email').props.keyboardType).toBe('email-address');
    expect(screen.getByText(/Everyone who can read this mailbox can log in as this person\./)).toBeTruthy();
  });
});
