import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { watchAlerts } from '@/test/alerts';
import { disk, originalsLeft, phone, resetPhone } from '@/test/phonePhotos';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { ComplaintFormScreen } from './ComplaintFormScreen';
import { COMPLAINT_ID, HOSTILE, mine, MINE, resident } from './complaintTestData';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-image-manipulator', () => jest.requireActual('@/test/phonePhotos').manipulator);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ replace: mockReplace, push: jest.fn() }) }));

const RAISE = `POST ${MINE}`;
const UPLOAD = 'POST /api/v1/complaint-photos';
const ONE = [{ flatId: 'f1', label: 'A-302' }];
const TWO = [...ONE, { flatId: 'f2', label: 'B-101' }];
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
let alerts: ReturnType<typeof watchAlerts>;

beforeEach(() => {
  resetPhone();
  mockReplace.mockClear();
  alerts = watchAlerts();
});

async function open(routes: Routes = {}, flats: object[] = ONE) {
  let uploads = 0;
  const s = fakeServer({
    'GET /api/v1/me': () => json(resident),
    'GET /api/v1/my-flats': () => json(flats),
    [RAISE]: () => json(mine(), 201),
    [UPLOAD]: () => json({ id: `p${++uploads}`, kind: 'JPEG', width: 4, height: 3 }, 201),
    ...routes,
  });
  await renderApp(<ComplaintFormScreen />, { fetch: s.fetch });
  if (flats.length > 0) await screen.findByTestId('category');
  return s;
}
type Server = Awaited<ReturnType<typeof open>>;
const sent = (s: Server) => s.calls.filter((c) => c.key === RAISE);
const put = (id: string, value: string) => fireEvent.changeText(screen.getByTestId(id), value);
const press = (id: string) => fireEvent.press(screen.getByTestId(id));
const enabled = (id: string) =>
  waitFor(() => expect(screen.getByTestId(id).props.accessibilityState).toMatchObject({ disabled: false }));
async function fill() {
  await press('category-WATER_PLUMBING');
  await press('about-FLAT');
  await put('title', '\u00a0Water leaking ');
  await put('description', HOSTILE);
}
async function addPhoto(from: 'Take a photo' | 'Choose from gallery' = 'Take a photo') {
  await press('photos-add');
  await alerts.answer(from);
}
const FILLED = {
  category: 'WATER_PLUMBING',
  about: 'FLAT',
  flatId: 'f1',
  title: 'Water leaking',
  description: HOSTILE,
  photoIds: [] as string[],
};
const opened = () => waitFor(() => expect(mockReplace).toHaveBeenCalledWith(`/complaints/${COMPLAINT_ID}`));

describe('raise a complaint on the phone (S-56; F-009 US-2)', () => {
  it('says who reads it, what to do in an emergency and what not to photograph (AC-2.1, 15.6)', async () => {
    await open();
    await waitFor(() =>
      expect(screen.getByTestId('who-reads').props.children).toBe(
        'The Society Admin and the Committee members of Green Meadows Society can read this complaint and see your name and flat. Other residents cannot.',
      ),
    );
    expect(screen.getByTestId('emergency').props.children).toBe(
      'For an emergency (fire, a person stuck in the lift, a smell of gas) call the security desk or the emergency numbers. HSP is not watched at night.',
    );
    expect(screen.getByTestId('photos-privacy').props.children).toBe(
      'Do not add photos of other people, of vehicle numbers or of documents unless the problem cannot be shown otherwise.',
    );
    expect(screen.getByText('JPEG or PNG · up to 3 · 5 MB each')).toBeTruthy();
  });

  it('with one flat it is chosen already; the texts are sent as typed (AC-2.2, 2.3, 2.5)', async () => {
    const s = await open();
    await fill();
    expect(screen.getByTestId('category-chosen').props.children).toBe('Water supply and plumbing');
    expect(screen.getByTestId('flat-f1').props.accessibilityState).toMatchObject({ selected: true });
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([FILLED]);
  });

  it('with several flats one of them has to be chosen (AC-2.3, 2.4)', async () => {
    const s = await open({}, TWO);
    await fill();
    await press('send');
    expect(await screen.findByText('Choose one of the flats you are linked to now')).toBeTruthy();
    expect(sent(s)).toEqual([]);
    await press('flat-f2');
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([{ ...FILLED, flatId: 'f2' }]);
  });

  it('a common area has a place and no flat; a place is not sent for "My flat" (AC-2.3)', async () => {
    const s = await open({ [RAISE]: () => problem(400, 'SOMETHING') });
    await fill();
    await press('about-COMMON_AREA');
    expect(screen.queryByTestId('flat')).toBeNull();
    await put('place', ' B wing lift ');
    await press('send');
    await waitFor(() => expect(sent(s)).toHaveLength(1));
    await enabled('send');
    await press('about-FLAT');
    await press('send');
    await waitFor(() => expect(sent(s)).toHaveLength(2));
    const { flatId, ...rest } = FILLED;
    expect(sent(s).map((c) => c.body)).toEqual([
      { ...rest, about: 'COMMON_AREA', place: 'B wing lift' },
      { ...rest, flatId },
    ]);
  });

  it('shows every wrong field at once and sends nothing (AC-2.4)', async () => {
    const s = await open();
    await press('send');
    expect(await screen.findAllByText('This field is required')).toHaveLength(4);
    await put('title', 'ab');
    await put('description', 'zero\u200bwidth text');
    await press('about-COMMON_AREA');
    await put('place', 'x'.repeat(81));
    await press('send');
    for (const text of [
      'Write 3 to 120 characters',
      'This text contains characters that are not allowed',
      'Write at most 80 characters',
      'Please correct the marked fields.',
    ])
      expect(await screen.findByText(text)).toBeTruthy();
    expect(sent(s)).toEqual([]);
  });

  it('shows the errors of the server at the fields: the link to the flat ended meanwhile (AC-2.7)', async () => {
    await open({
      [RAISE]: () =>
        problem(400, 'VALIDATION_FAILED', {
          fieldErrors: [{ field: 'flatId', messageKey: 'validation.complaint.flat' }],
        }),
    });
    await fill();
    await press('send');
    expect(await screen.findByText('Choose one of the flats you are linked to now')).toBeTruthy();
    expect(screen.getByTestId('description').props.value).toBe(HOSTILE);
  });

  it('keeps everything and the key after a lost connection (AC-2.6)', async () => {
    let broken = true;
    const s = await open({
      [RAISE]: () => {
        if (!broken) return json(mine(), 201);
        broken = false;
        throw new TypeError('network');
      },
    });
    await fill();
    await press('send');
    expect(await screen.findByText(/The server cannot be reached/)).toBeTruthy();
    expect(screen.getByTestId('description').props.value).toBe(HOSTILE);
    await press('send');
    await opened();
    const keys = sent(s).map((c) => c.headers.get('Idempotency-Key'));
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBeTruthy();
    expect(keys[1]).toBe(keys[0]);
  });

  it('says when the next complaint is possible (AC-15.1)', async () => {
    await open({ [RAISE]: () => problem(409, 'COMPLAINT_DAILY_LIMIT', { nextAt: '2026-12-25T06:30:00Z' }) });
    await fill();
    await press('send');
    expect(await screen.findByText(/The next one is possible after 25-Dec-2026, 12:00 PM\./)).toBeTruthy();
  });

  it('a person without a current flat gets no form (AC-2.8)', async () => {
    await open({}, []);
    expect(await screen.findByTestId('complaints-not-linked')).toBeTruthy();
    expect(screen.queryByTestId('send')).toBeNull();
  });
});

describe('photos of a complaint on the phone (F-009 US-3)', () => {
  it('from the camera and from the gallery; nothing of them stays on the phone (AC-3.1, 3.5, 3.12)', async () => {
    const s = await open();
    await fill();
    await addPhoto();
    await screen.findByTestId('photos-item-1');
    await enabled('send');
    await addPhoto('Choose from gallery');
    await screen.findByTestId('photos-item-2');
    await enabled('send');
    expect(phone.calls).toEqual(expect.arrayContaining(['camera', 'gallery']));
    expect(originalsLeft()).toBe(0);
    expect(disk.size).toBe(0);
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([{ ...FILLED, photoIds: ['p1', 'p2'] }]);
  });

  it('one can be taken away before sending (AC-3.4)', async () => {
    const s = await open({ 'DELETE /api/v1/complaint-photos/p1': () => new Response(null, { status: 204 }) });
    await fill();
    await addPhoto();
    await screen.findByTestId('photos-item-1');
    await enabled('send');
    await press('photos-remove-1');
    await waitFor(() => expect(s.count('DELETE /api/v1/complaint-photos/p1')).toBe(1));
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([FILLED]);
  });

  it('camera refused: explained, and the complaint can be sent without a photo (AC-3.5)', async () => {
    phone.permission = { granted: false, canAskAgain: false };
    const s = await open();
    await fill();
    await addPhoto();
    expect(await screen.findByTestId('photos-camera-refused')).toBeTruthy();
    expect(screen.getByTestId('photos-settings')).toBeTruthy();
    expect(s.count(UPLOAD)).toBe(0);
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([FILLED]);
  });

  it('a failed photo stays and blocks "Send" until it is removed (AC-3.9, 3.11)', async () => {
    const s = await open({ [UPLOAD]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE') });
    await fill();
    await addPhoto();
    expect(
      await screen.findByText('Photos cannot be saved right now. Send the complaint without photos or try again.'),
    ).toBeTruthy();
    await press('send');
    expect(await screen.findByText('This file was not uploaded. Remove it or choose it again.')).toBeTruthy();
    expect(screen.getByTestId('photos-item-1')).toBeTruthy();
    expect(sent(s)).toEqual([]);
    await press('photos-remove-1');
    await press('send');
    await opened();
    expect(sent(s).map((c) => c.body)).toEqual([FILLED]);
  });

  it('after three there is no fourth (AC-3.2)', async () => {
    await open();
    for (const n of [1, 2, 3]) {
      await addPhoto();
      await screen.findByTestId(`photos-item-${n}`);
      await enabled('send');
    }
    expect(screen.getByTestId('photos-full').props.children).toBe('At most 3 files can be attached.');
    expect(screen.queryByTestId('photos-add')).toBeNull();
  });
});
