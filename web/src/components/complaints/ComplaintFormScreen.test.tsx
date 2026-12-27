import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeServer, json, problem, renderApp, router } from '@/test/renderApp';
import { ComplaintFormScreen } from './ComplaintFormScreen';
import { COMPLAINT_ID, HOSTILE, mine, MINE, pdfFile, photoFile, resident } from './complaintTestData';

// the browser's canvas does not exist here; shrinkImage has its own tests
const { shrinkImage } = vi.hoisted(() => ({ shrinkImage: vi.fn() }));
vi.mock('@/components/files/shrinkImage', () => ({ shrinkImage }));

const RAISE = `POST ${MINE}`;
const UPLOAD = 'POST /api/v1/complaint-photos';
const ONE = [{ flatId: 'f1', label: 'A-302' }];
const TWO = [...ONE, { flatId: 'f2', label: 'B-101' }];
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;

async function open(routes: Routes = {}, flats: object[] = ONE) {
  let uploads = 0;
  const s = fakeServer({
    'GET /api/v1/me': () => json(resident),
    'GET /api/v1/my-flats': () => json(flats),
    [RAISE]: () => json(mine(), 201),
    [UPLOAD]: () => json({ id: `p${++uploads}`, kind: 'JPEG', width: 4, height: 3 }, 201),
    ...routes,
  });
  renderApp(<ComplaintFormScreen />, { fetch: s.fetch });
  if (flats.length > 0) await screen.findByLabelText('Category');
  return s;
}
const bodies = (s: Awaited<ReturnType<typeof open>>) => s.calls.filter((c) => c.key === RAISE).map((c) => c.body);
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls.flatMap(([r]) => r.headers.get('Idempotency-Key') ?? []);
const put = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const send = () => userEvent.click(screen.getByRole('button', { name: 'Send complaint' }));
const attach = (...files: File[]) => fireEvent.change(screen.getByLabelText('Add photos'), { target: { files } });
const fill = () => {
  put('Category', 'WATER_PLUMBING');
  fireEvent.click(screen.getByLabelText('My flat'));
  put('Title', '\u00a0Water leaking ');
  put('Description', HOSTILE);
};
const FILLED = {
  category: 'WATER_PLUMBING',
  about: 'FLAT',
  flatId: 'f1',
  title: 'Water leaking',
  description: HOSTILE,
  photoIds: [] as string[],
};
const NOT_UPLOADED = 'This file was not uploaded. Remove it or choose it again.';

beforeEach(() => {
  router.push.mockClear();
  shrinkImage.mockReset().mockImplementation(async (file: File) => ({ blob: file, preview: null, problem: null }));
});

describe('raise a complaint (S-56; F-009 US-2)', () => {
  it('says who reads it, what to do in an emergency and what not to photograph (AC-2.1, 15.6)', async () => {
    await open();
    await waitFor(() =>
      expect(screen.getByTestId('who-reads')).toHaveTextContent(
        'The Society Admin and the Committee members of Green Meadows Society can read this complaint and see your name and flat. Other residents cannot.',
      ),
    );
    expect(screen.getByTestId('emergency')).toHaveTextContent(
      'For an emergency (fire, a person stuck in the lift, a smell of gas) call the security desk or the emergency numbers. HSP is not watched at night.',
    );
    expect(screen.getByTestId('photo-privacy')).toHaveTextContent(
      'Do not add photos of other people, of vehicle numbers or of documents unless the problem cannot be shown otherwise.',
    );
    expect(screen.getByText('JPEG or PNG · up to 3 · 5 MB each')).toBeInTheDocument();
    expect(screen.getByLabelText('Add photos')).toHaveAttribute('accept', 'image/jpeg,image/png');
  });

  it('with one flat it is chosen already; the texts are sent as typed (AC-2.2, 2.3, 2.5)', async () => {
    const s = await open();
    fill();
    expect(screen.getByLabelText('Flat')).toHaveValue('f1');
    await send();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/complaints/${COMPLAINT_ID}`));
    expect(bodies(s)).toEqual([FILLED]);
  });

  it('with several flats one of them has to be chosen (AC-2.3, 2.4)', async () => {
    const s = await open({}, TWO);
    fill();
    expect(
      within(screen.getByLabelText('Flat'))
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual(['Choose a flat', 'A-302', 'B-101']);
    await send();
    expect(await screen.findByText('Choose one of the flats you are linked to now')).toBeInTheDocument();
    expect(s.count(RAISE)).toBe(0);
    put('Flat', 'f2');
    await send();
    await waitFor(() => expect(bodies(s)).toEqual([{ ...FILLED, flatId: 'f2' }]));
  });

  it('a common area has a place that may stay empty, and no flat (AC-2.3)', async () => {
    const s = await open();
    fill();
    fireEvent.click(screen.getByLabelText('Common area'));
    expect(screen.queryByLabelText('Flat')).toBeNull();
    put('Place in the common area', ' B wing lift, 3rd floor ');
    await send();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    const { category, title, description, photoIds } = FILLED;
    expect(bodies(s)).toEqual([
      { category, title, description, photoIds, about: 'COMMON_AREA', place: 'B wing lift, 3rd floor' },
    ]);
  });

  it('a place typed before "My flat" was chosen is not sent', async () => {
    const s = await open();
    fill();
    fireEvent.click(screen.getByLabelText('Common area'));
    put('Place in the common area', 'Gate');
    fireEvent.click(screen.getByLabelText('My flat'));
    await send();
    await waitFor(() => expect(bodies(s)).toEqual([FILLED]));
  });

  it('shows every wrong field at once and sends nothing (AC-2.4)', async () => {
    const s = await open();
    await send();
    expect(await screen.findAllByText('This field is required')).toHaveLength(4);
    put('Title', 'ab');
    put('Description', 'zero\u200bwidth text');
    fireEvent.click(screen.getByLabelText('Common area'));
    put('Place in the common area', 'x'.repeat(81));
    await send();
    expect(await screen.findByText('Write 3 to 120 characters')).toBeInTheDocument();
    expect(screen.getByText('This text contains characters that are not allowed')).toBeInTheDocument();
    expect(screen.getByText('Write at most 80 characters')).toBeInTheDocument();
    expect(screen.getByText('Please correct the marked fields.')).toBeInTheDocument();
    expect(screen.getByLabelText('Title')).toHaveAttribute('aria-invalid', 'true');
    expect(s.count(RAISE)).toBe(0);
  });

  it('shows the errors of the server at the fields: the link to the flat ended meanwhile (AC-2.7)', async () => {
    await open({
      [RAISE]: () =>
        problem(400, 'VALIDATION_FAILED', {
          fieldErrors: [{ field: 'flatId', messageKey: 'validation.complaint.flat' }],
        }),
    });
    fill();
    await send();
    expect(await screen.findByText('Choose one of the flats you are linked to now')).toBeInTheDocument();
    expect(screen.getByLabelText('Description')).toHaveValue(HOSTILE);
  });

  it('one request for a double press, the same key after a lost connection (AC-2.6)', async () => {
    let broken = true;
    const s = await open({
      [RAISE]: async () => {
        await new Promise((done) => setTimeout(done, 100));
        if (!broken) return json(mine(), 201);
        broken = false;
        throw new TypeError('network');
      },
    });
    fill();
    await userEvent.dblClick(screen.getByRole('button', { name: 'Send complaint' }));
    expect(await screen.findByTestId('complaint-failure')).toHaveTextContent('The server cannot be reached.');
    expect(s.count(RAISE)).toBe(1);
    expect(screen.getByLabelText('Description')).toHaveValue(HOSTILE);
    await send();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    expect(keys(s)).toHaveLength(2);
    expect(new Set(keys(s)).size).toBe(1);
  });

  it('says when the next complaint is possible (AC-15.1)', async () => {
    await open({ [RAISE]: () => problem(409, 'COMPLAINT_DAILY_LIMIT', { nextAt: '2026-12-25T06:30:00Z' }) });
    fill();
    await send();
    expect(await screen.findByTestId('complaint-failure')).toHaveTextContent(
      'The next one is possible after 25-Dec-2026, 12:00 PM.',
    );
  });

  it('a person without a current flat gets no form (AC-2.8)', async () => {
    await open({}, []);
    expect(await screen.findByTestId('complaints-not-linked')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Send complaint' })).toBeNull();
  });
});

describe('photos of a complaint (F-009 US-3)', () => {
  it('are uploaded at once and sent with the complaint; one can be taken away before (AC-3.1, 3.4)', async () => {
    const s = await open({ 'DELETE /api/v1/complaint-photos/p1': () => new Response(null, { status: 204 }) });
    fill();
    attach(photoFile('a.jpg'), photoFile('b.jpg'));
    await screen.findByRole('button', { name: 'Remove Picture 2' });
    await waitFor(() => expect(s.count(UPLOAD)).toBe(2));
    expect(shrinkImage).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Send complaint' })).toBeEnabled());
    await userEvent.click(screen.getByRole('button', { name: 'Remove Picture 1' }));
    await waitFor(() => expect(s.count('DELETE /api/v1/complaint-photos/p1')).toBe(1));
    await send();
    await waitFor(() => expect(bodies(s)).toEqual([{ ...FILLED, photoIds: ['p2'] }]));
  });

  it('a PDF is refused with the text for complaints and nothing is sent to the server (AC-3.3)', async () => {
    const s = await open();
    attach(pdfFile());
    expect(await screen.findByText('Only photos (JPEG or PNG) can be attached to a complaint.')).toBeInTheDocument();
    expect(s.count(UPLOAD)).toBe(0);
  });

  it('a failed photo blocks "Send" until it is removed (AC-3.9, B-068)', async () => {
    const s = await open();
    fill();
    attach(pdfFile('scan.pdf'));
    await screen.findByText('Only photos (JPEG or PNG) can be attached to a complaint.');
    // choosing a good one does not hide the failed one
    attach(photoFile());
    await screen.findByRole('button', { name: 'Remove Picture 1' });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Send complaint' })).toBeEnabled());
    await send();
    expect(await screen.findByText(NOT_UPLOADED)).toBeInTheDocument();
    expect(screen.getByText('scan.pdf')).toBeInTheDocument();
    expect(s.count(RAISE)).toBe(0);
    await userEvent.click(screen.getByRole('button', { name: 'Remove scan.pdf' }));
    await send();
    await waitFor(() => expect(bodies(s)).toEqual([{ ...FILLED, photoIds: ['p1'] }]));
  });

  it('when the storage is down the photo says so, and the complaint can go without it (AC-3.11)', async () => {
    const s = await open({ [UPLOAD]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE') });
    fill();
    attach(photoFile());
    expect(
      await screen.findByText('Photos cannot be saved right now. Send the complaint without photos or try again.'),
    ).toBeInTheDocument();
    await send();
    expect(s.count(RAISE)).toBe(0);
    await userEvent.click(screen.getByRole('button', { name: 'Remove kitchen.jpg' }));
    await send();
    await waitFor(() => expect(bodies(s)).toEqual([FILLED]));
  });

  it('a fourth photo is refused (AC-3.2)', async () => {
    const s = await open();
    attach(photoFile('1.jpg'), photoFile('2.jpg'), photoFile('3.jpg'), photoFile('4.jpg'));
    expect(await screen.findByText('At most 3 files can be attached.')).toBeInTheDocument();
    // the first three are taken; a test that ends while they are on their way lets them finish after the page is gone
    await screen.findByRole('button', { name: 'Remove Picture 3' });
    await waitFor(() => expect(s.count(UPLOAD)).toBe(3));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Send complaint' })).toBeEnabled());
  });
});
