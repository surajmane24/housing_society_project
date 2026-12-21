import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert, type AlertButton } from 'react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { FlatFormScreen } from './FlatFormScreen';
import { FlatScreen } from './FlatScreen';
import { FlatsListScreen } from './FlatsListScreen';
import { WingsScreen } from './WingsScreen';

jest.setTimeout(30000);
const mockPush = jest.fn();
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: mockReplace }) }));

const BASE = ['PROFILE_OWN', 'SESSION_OWN', 'FLATS_VIEW'];
const admin = { ...ME, permissions: [...BASE, 'FLATS_EDIT'] };
const viewer = { ...ME, permissions: BASE };
const WING = '00000000-0000-4000-8000-000000000005';
const FLAT = '00000000-0000-4000-8000-000000000201';
const wing = (code: string, flats = 0) => ({
  id: WING,
  code,
  name: `Wing ${code}`,
  flatCount: flats,
  occupiedFlatCount: 0,
  version: 2,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });
const flatRow = (extra: Record<string, unknown> = {}) => ({
  id: FLAT,
  label: 'A-302',
  wingId: WING,
  floor: 3,
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  occupancy: 'VACANT',
  agreementExpired: false,
  version: 1,
  ...extra,
});
const flatDetails = {
  id: FLAT,
  label: 'A-302',
  wing: { id: WING, code: 'A', name: 'North' },
  number: '302',
  floor: 3,
  type: 'SHOP',
  use: 'COMMERCIAL',
  area: '850.50',
  areaBasis: 'CARPET',
  ownerLivesHere: true,
  occupancy: 'VACANT',
  hasHistory: false,
  ownerHousehold: { members: [] },
  version: 4,
};
const body = (s: ReturnType<typeof fakeServer>, key: string) => s.calls.find((c) => c.key === key)?.body;
const confirmQuestion = (spy: jest.SpiedFunction<typeof Alert.alert>) => {
  const buttons = spy.mock.calls.at(-1)![2] as AlertButton[];
  return act(async () => buttons.at(-1)!.onPress?.());
};

let alertSpy: jest.SpiedFunction<typeof Alert.alert>;
beforeEach(() => {
  mockPush.mockClear();
  mockReplace.mockClear();
  alertSpy = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
});
afterEach(() => alertSpy.mockRestore());

describe('wings (S-11)', () => {
  it('lists the wings and gives a viewer no buttons', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json(page([wing('A', 3)])),
    });
    await renderApp(<WingsScreen />, { fetch: s.fetch, start: true });
    expect(await screen.findByText('A – Wing A', {}, { timeout: 8000 })).toBeOnTheScreen();
    expect(screen.queryByTestId('wing-add')).toBeNull();
    expect(screen.queryByTestId('wing-delete-A')).toBeNull();
  });

  it('shows the answer "already used" at the code', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A')])),
      'POST /api/v1/wings': () =>
        problem(409, 'DUPLICATE_VALUE', {
          fieldErrors: [{ field: 'code', messageKey: 'validation.duplicate', message: 'x' }],
        }),
    });
    await renderApp(<WingsScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('wing-add', {}, { timeout: 8000 }));
    await fireEvent.changeText(screen.getByTestId('wing-code'), 'a');
    await fireEvent.press(screen.getByTestId('wing-save'));
    expect(await screen.findByText('This value is already used')).toBeOnTheScreen();
  });

  it('refuses a code with a space before it is sent', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/wings': () => json(page([])) });
    await renderApp(<WingsScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('wing-add', {}, { timeout: 8000 }));
    await fireEvent.changeText(screen.getByTestId('wing-code'), 'A B');
    await fireEvent.press(screen.getByTestId('wing-save'));
    expect(await screen.findByTestId('wing-code-error')).toBeOnTheScreen();
    expect(s.count('POST /api/v1/wings')).toBe(0);
  });

  it('asks before a new code is saved for a wing that has flats', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A', 12)])),
      [`PUT /api/v1/wings/${WING}`]: () => json(wing('B', 12)),
    });
    await renderApp(<WingsScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('wing-edit-A', {}, { timeout: 8000 }));
    await fireEvent.changeText(screen.getByTestId('wing-code'), 'B');
    await fireEvent.press(screen.getByTestId('wing-save'));
    await waitFor(() => expect(alertSpy).toHaveBeenCalled());
    expect(alertSpy.mock.calls.at(-1)![1]).toContain('Flats in this wing: 12');
    expect(s.count(`PUT /api/v1/wings/${WING}`)).toBe(0);
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(s.count(`PUT /api/v1/wings/${WING}`)).toBe(1));
    expect(body(s, `PUT /api/v1/wings/${WING}`)).toEqual({ code: 'B', name: 'Wing A', version: 2 });
  });

  it('explains why a wing with flats cannot be deleted', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A', 2)])),
      [`DELETE /api/v1/wings/${WING}`]: () => problem(409, 'WING_HAS_FLATS'),
    });
    await renderApp(<WingsScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('wing-delete-A', {}, { timeout: 8000 }));
    await confirmQuestion(alertSpy);
    expect(await screen.findByText(/A wing that has flats cannot be deleted/)).toBeOnTheScreen();
  });
});

describe('flats list (S-12)', () => {
  it('shows the flat with type, use and area with its unit, and opens it', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flats': () => json(page([flatRow(), flatRow({ id: 'x2', label: 'B-1', agreementExpired: true })])),
      'GET /api/v1/wings': () => json(page([wing('A', 1)])),
    });
    await renderApp(<FlatsListScreen />, { fetch: s.fetch, start: true });
    expect(await screen.findByText('A-302', {}, { timeout: 8000 })).toBeOnTheScreen();
    expect(screen.getAllByText(/850\.50 sq\.ft/).length).toBeGreaterThan(0);
    expect(screen.getByText('Agreement expired')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId(`flat-${FLAT}`));
    expect(mockPush).toHaveBeenCalledWith(`/flats/${FLAT}`);
    await fireEvent.press(screen.getByTestId('flat-add'));
    expect(mockPush).toHaveBeenCalledWith('/flats/new');
  });

  it('offers no "Add flat" to a viewer, and sends the admin to the wings when there is no wing', async () => {
    const viewerServer = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flats': () => json(page([flatRow()])),
      'GET /api/v1/wings': () => json(page([wing('A')])),
    });
    const first = await renderApp(<FlatsListScreen />, { fetch: viewerServer.fetch, start: true });
    await screen.findByText('A-302', {}, { timeout: 8000 });
    expect(screen.queryByTestId('flat-add')).toBeNull();
    first.unmount();
    const noWings = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flats': () => json(page([])),
      'GET /api/v1/wings': () => json(page([])),
    });
    await renderApp(<FlatsListScreen />, { fetch: noWings.fetch, start: true });
    expect(
      await screen.findByText('Add a wing first, then you can add flats.', {}, { timeout: 8000 }),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('flats-to-wings'));
    expect(mockPush).toHaveBeenCalledWith('/wings');
  });
});

describe('flat form (S-12)', () => {
  const wingsPage = page([wing('A', 1)]);

  async function fill(number: string, floor: string, area: string) {
    await fireEvent.press(await screen.findByTestId(`flat-wing-${WING}`, {}, { timeout: 8000 }));
    await fireEvent.changeText(screen.getByTestId('flat-number'), number);
    await fireEvent.changeText(screen.getByTestId('flat-floor'), floor);
    await fireEvent.changeText(screen.getByTestId('flat-area'), area);
  }

  it('fills the use from the type and sends the flat as the API wants it', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wingsPage),
      'POST /api/v1/flats': () => json(flatDetails, 201),
    });
    await renderApp(<FlatFormScreen />, { fetch: s.fetch, start: true });
    await fill('302', '3', '850.50');
    await fireEvent.press(screen.getByTestId('flat-type-SHOP'));
    expect(screen.getByTestId('flat-use-COMMERCIAL').props.accessibilityState.selected).toBe(true);
    await fireEvent.press(screen.getByTestId('flat-save'));
    await waitFor(() => expect(s.count('POST /api/v1/flats')).toBe(1));
    expect(body(s, 'POST /api/v1/flats')).toEqual({
      wingId: WING,
      number: '302',
      floor: 3,
      type: 'SHOP',
      use: 'COMMERCIAL',
      area: '850.50',
      ownerLivesHere: true,
    });
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith(`/flats/${FLAT}`));
  });

  it.each([
    ['A 302', '3', '850', 'flat-number-error'],
    ['302', '201', '850', 'flat-floor-error'],
    ['302', '3', '0', 'flat-area-error'],
    ['302', '3', '850.255', 'flat-area-error'],
  ])('refuses number %j, floor %j, area %j before anything is sent', async (number, floor, area, errorId) => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/wings': () => json(wingsPage) });
    await renderApp(<FlatFormScreen />, { fetch: s.fetch, start: true });
    await fill(number, floor, area);
    await fireEvent.press(screen.getByTestId('flat-save'));
    expect(await screen.findByTestId(errorId)).toBeOnTheScreen();
    expect(s.count('POST /api/v1/flats')).toBe(0);
  });

  it('shows "already used" at the number when the server says it is taken', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wingsPage),
      'POST /api/v1/flats': () =>
        problem(409, 'DUPLICATE_VALUE', {
          fieldErrors: [{ field: 'number', messageKey: 'validation.duplicate', message: 'x' }],
        }),
    });
    await renderApp(<FlatFormScreen />, { fetch: s.fetch, start: true });
    await fill('302', '3', '850');
    await fireEvent.press(screen.getByTestId('flat-save'));
    expect(await screen.findByText('This value is already used')).toBeOnTheScreen();
  });

  it('loads the flat to change and sends the version it saw', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wingsPage),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
      [`PUT /api/v1/flats/${FLAT}`]: () => json(flatDetails),
    });
    await renderApp(<FlatFormScreen id={FLAT} />, { fetch: s.fetch, start: true });
    await waitFor(() => expect(screen.getByTestId('flat-number').props.value).toBe('302'), { timeout: 8000 });
    await fireEvent.press(screen.getByTestId('flat-save'));
    await waitFor(() => expect(s.count(`PUT /api/v1/flats/${FLAT}`)).toBe(1));
    expect(body(s, `PUT /api/v1/flats/${FLAT}`)).toMatchObject({ version: 4, area: '850.50', floor: 3 });
  });
});

describe('flat (S-13, flat data)', () => {
  it('shows the data with the unit, and no change buttons to a viewer', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    expect(await screen.findByTestId('flat-label', {}, { timeout: 8000 })).toHaveTextContent('Flat A-302');
    expect(screen.getByText('850.50 sq.ft')).toBeOnTheScreen();
    expect(screen.getByText('A – North')).toBeOnTheScreen();
    expect(screen.queryByTestId('flat-edit')).toBeNull();
    expect(screen.queryByTestId('flat-delete')).toBeNull();
  });

  it('has the dues account button only with DUES_VIEW (F-005 AC-6.4)', async () => {
    const withDues = { ...viewer, permissions: [...viewer.permissions, 'DUES_VIEW'] };
    const s = fakeServer({
      'GET /api/v1/me': () => json(withDues),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    expect(await screen.findByTestId('flat-account', {}, { timeout: 8000 })).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('flat-account'));
    expect(mockPush).toHaveBeenCalledWith(`/dues/${FLAT}`);
  });

  it('shows no dues account button without DUES_VIEW', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    await screen.findByTestId('flat-label', {}, { timeout: 8000 });
    expect(screen.queryByTestId('flat-account')).toBeNull();
  });

  it('says so when the flat does not exist', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${FLAT}`]: () => problem(404, 'NOT_FOUND'),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    expect(await screen.findByText('This flat does not exist.', {}, { timeout: 8000 })).toBeOnTheScreen();
  });

  it('deletes after the confirmation and goes back to the list; a flat with history shows why not', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
      [`DELETE /api/v1/flats/${FLAT}`]: () => new Response(null, { status: 204 }),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('flat-delete', {}, { timeout: 8000 }));
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/flats'));
    expect(s.calls.find((c) => c.key.startsWith('DELETE'))).toBeDefined();
  });

  it('explains why a flat with history cannot be deleted', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${FLAT}`]: () => json(flatDetails),
      [`DELETE /api/v1/flats/${FLAT}`]: () => problem(409, 'FLAT_HAS_HISTORY'),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('flat-delete', {}, { timeout: 8000 }));
    await confirmQuestion(alertSpy);
    expect(await screen.findByText('This flat has or had residents, so it cannot be deleted.')).toBeOnTheScreen();
  });
});
