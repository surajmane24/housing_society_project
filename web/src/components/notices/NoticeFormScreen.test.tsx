import { todayIst } from '@hsp/shared/format';
import { noticeDayLimits } from '@hsp/shared/validation';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp, router } from '@/test/renderApp';
import { NoticeFormScreen } from './NoticeFormScreen';
import { draft, HOSTILE, manage, manager, notice, NOTICE_ID, NOTICE_URL } from './noticeTestData';

const CREATE = 'POST /api/v1/notices';
const CHANGE = `PUT ${NOTICE_URL}`;
const PUBLISH = `POST ${NOTICE_URL}/publish`;
const PIN = `POST ${NOTICE_URL}/pin`;
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
const server = (routes: Routes = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(manager),
    'GET /api/v1/notices/audience': () => json({ recipients: 410, urgentLeft: 3, urgentNextAt: null }),
    [`GET ${NOTICE_URL}`]: () => json(draft()),
    [CREATE]: () => json(draft(), 201),
    ...routes,
  });
const bodies = (s: ReturnType<typeof server>, key: string) => s.calls.filter((c) => c.key === key).map((c) => c.body);
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls.flatMap(([r]) => r.headers.get('Idempotency-Key') ?? []);
const press = (name: string) => userEvent.click(screen.getByRole('button', { name }));
const put = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const fill = () => {
  put('Title', '\u00a0Water supply ');
  put('Category', 'WATER_ELECTRICITY');
  put('Text', HOSTILE);
};
const FILLED = { title: 'Water supply', category: 'WATER_ELECTRICITY', text: HOSTILE };
const confirm = async () =>
  userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Publish' }));
const change = async (s: ReturnType<typeof server>) => {
  renderApp(<NoticeFormScreen id={NOTICE_ID} />, { fetch: s.fetch });
  await screen.findByLabelText('Title');
};
beforeEach(() => router.push.mockClear());

describe('new notice (S-53; F-008 US-2, US-4)', () => {
  it('opens empty, with no last day and nothing ticked, the warning about personal data, and no files yet (AC-2.1)', () => {
    renderApp(<NoticeFormScreen />, { fetch: server().fetch });
    for (const label of ['Title', 'Category', 'Text', 'Show until (optional)'])
      expect(screen.getByLabelText(label)).toHaveValue('');
    expect(screen.getByLabelText('Pin to the top')).not.toBeChecked();
    expect(screen.getByLabelText('Publish as Urgent')).not.toBeChecked();
    expect(
      screen.getByText(
        'Everybody in the society can read a published notice. Do not write phone numbers, dues of named flats or other personal data.',
      ),
    ).toBeInTheDocument();
    const { min, max } = noticeDayLimits(todayIst());
    expect(screen.getByLabelText('Show until (optional)')).toHaveAttribute('min', min);
    expect(screen.getByLabelText('Show until (optional)')).toHaveAttribute('max', max);
    expect(document.querySelector('input[type="file"]')).toBeNull();
  });

  it('saves a draft with exactly what was typed, without a message or a question (AC-2.2, 2.4)', async () => {
    const s = server();
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    await userEvent.click(screen.getByLabelText('Pin to the top'));
    await press('Save as draft');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/notices/${NOTICE_ID}`));
    expect(bodies(s, CREATE)).toEqual([{ ...FILLED, publish: false, urgent: false, pinned: false }]);
    expect(s.count('GET /api/v1/notices/audience')).toBe(0);
    expect(screen.getByRole('button', { name: 'Save as draft' })).toBeDisabled();
  });

  it('counts the characters as the server does: an emoji is one, spaces at the ends are none', () => {
    renderApp(<NoticeFormScreen />, { fetch: server().fetch });
    expect(screen.getByText('0 / 5,000')).toBeInTheDocument();
    put('Text', ' 😀a\nb\u3000');
    expect(screen.getByText('4 / 5,000')).toBeInTheDocument();
  });

  it.each(['Save as draft', 'Publish'])(
    '"%s" shows every wrong field at once and sends nothing (AC-2.3)',
    async (name) => {
      const s = server();
      renderApp(<NoticeFormScreen />, { fetch: s.fetch });
      put('Title', 'ab');
      put('Text', 'zero\u200bwidth');
      put('Show until (optional)', '2020-01-01');
      await press(name);
      expect(await screen.findByText('Enter 3 to 120 characters')).toBeInTheDocument();
      expect(screen.getByText('This field is required')).toBeInTheDocument();
      expect(screen.getByText('This text contains characters that are not allowed')).toBeInTheDocument();
      expect(screen.getByText(/^Choose a date from /)).toBeInTheDocument();
      expect(screen.getByText('Please correct the marked fields.')).toBeInTheDocument();
      expect(screen.queryByRole('alertdialog')).toBeNull();
      expect(s.calls.filter((c) => c.key.startsWith('POST') || c.key.includes('audience'))).toEqual([]);
      expect(screen.getByLabelText('Title')).toHaveValue('ab');
    },
  );

  it('shows the field errors of the server too', async () => {
    const s = server({
      [CREATE]: () =>
        problem(400, 'VALIDATION_FAILED', {
          fieldErrors: [{ field: 'title', messageKey: 'validation.text', message: 'x' }],
        }),
    });
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    await press('Save as draft');
    expect(await screen.findByText('This text contains characters that are not allowed')).toBeInTheDocument();
    expect(screen.queryByTestId('notice-failure')).toBeNull();
  });

  it('sends the same key again after a lost connection, and one request for a double click (AC-2.7)', async () => {
    let broken = true;
    const s = server({
      [CREATE]: async () => {
        // slow enough for the second click of the double click
        await new Promise((done) => setTimeout(done, 100));
        if (!broken) return json(draft(), 201);
        broken = false;
        throw new TypeError('network');
      },
    });
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    await userEvent.dblClick(screen.getByRole('button', { name: 'Save as draft' }));
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent('The server cannot be reached.');
    expect(s.count(CREATE)).toBe(1);
    expect(screen.getByLabelText('Text')).toHaveValue(HOSTILE);
    await press('Save as draft');
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    const sent = keys(s);
    expect(sent).toHaveLength(2);
    expect(new Set(sent).size).toBe(1);
  });

  it('leads to the saved notice when the form was saved with other values before', async () => {
    const s = server({ [CREATE]: () => problem(409, 'NOTICE_ALREADY_SAVED', { noticeId: 'n7' }) });
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    await press('Save as draft');
    expect(await screen.findByRole('link', { name: 'Open the saved notice' })).toHaveAttribute('href', '/notices/n7');
  });

  it('publishes in one step after the question, pinned and Urgent when ticked (AC-4.2, 4.5)', async () => {
    const s = server({ [CREATE]: () => json(notice({ manage: manage('PUBLISHED') }), 201) });
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    const { max } = noticeDayLimits(todayIst());
    put('Show until (optional)', max);
    await userEvent.click(screen.getByLabelText('Pin to the top'));
    await userEvent.click(screen.getByLabelText('Publish as Urgent'));
    await press('Publish');
    expect(await screen.findByRole('alertdialog')).toHaveTextContent(/Urgent: 410 people get a push message at once/);
    expect(s.count(CREATE)).toBe(0);
    await confirm();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/notices/${NOTICE_ID}`));
    expect(bodies(s, CREATE)).toEqual([{ ...FILLED, showUntil: max, publish: true, urgent: true, pinned: true }]);
    expect(s.count(PIN) + s.count(PUBLISH)).toBe(0);
  });

  it('a refused publish keeps the values and says why (AC-4.6, 5.2)', async () => {
    const s = server({ [CREATE]: () => problem(409, 'NOTICE_PIN_LIMIT') });
    renderApp(<NoticeFormScreen />, { fetch: s.fetch });
    fill();
    await userEvent.click(screen.getByLabelText('Pin to the top'));
    await press('Publish');
    await confirm();
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      /^At most 3 notices can be pinned. Unpin one first.$/,
    );
    expect(screen.getByLabelText('Title')).toHaveValue('\u00a0Water supply ');
    expect(router.push).not.toHaveBeenCalled();
  });
});

describe('change a draft', () => {
  it('sends the version that was opened, and an emptied last day as none', async () => {
    const s = server({
      [`GET ${NOTICE_URL}`]: () => json({ ...draft(), manage: manage('DRAFT', { showUntil: '2026-12-26' }) }),
      [CHANGE]: () => json(draft()),
    });
    await change(s);
    expect(screen.getByLabelText('Show until (optional)')).toHaveValue('2026-12-26');
    put('Show until (optional)', '');
    put('Title', 'Water again');
    await press('Save as draft');
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/notices/${NOTICE_ID}`));
    const { category, text } = draft();
    expect(bodies(s, CHANGE)).toEqual([{ title: 'Water again', category, text, version: 4 }]);
  });

  it('the second of two managers reads that somebody else was faster, and can open the notice again (AC-2.5)', async () => {
    const s = server({ [CHANGE]: () => problem(409, 'CONCURRENT_MODIFICATION') });
    await change(s);
    put('Title', 'My own title');
    await press('Save as draft');
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'This notice was changed by someone else. Please open it again.',
    );
    expect(screen.getByRole('link', { name: 'Open the notice again' })).toHaveAttribute(
      'href',
      `/notices/${NOTICE_ID}`,
    );
    expect(screen.getByLabelText('Title')).toHaveValue('My own title');
  });

  it('publishes a draft that nobody touched without saving it first', async () => {
    const s = server({ [PUBLISH]: () => json(notice({ manage: manage('PUBLISHED') })) });
    await change(s);
    await press('Publish');
    await confirm();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    expect(s.count(CHANGE) + s.count(PIN)).toBe(0);
    expect(bodies(s, PUBLISH)).toEqual([{ version: 4, urgent: false }]);
  });

  it('saves, publishes and pins, each step with the version of the one before', async () => {
    const s = server({
      [CHANGE]: () => json({ ...draft(), manage: manage('DRAFT', { version: 5 }) }),
      [PUBLISH]: () => json(notice({ manage: manage('PUBLISHED', { version: 6 }) })),
      [PIN]: () => json(notice({ manage: manage('PUBLISHED', { version: 7 }) })),
    });
    await change(s);
    put('Title', 'Water again');
    await userEvent.click(screen.getByLabelText('Pin to the top'));
    await press('Publish');
    await confirm();
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/notices/${NOTICE_ID}`));
    expect(bodies(s, CHANGE)).toMatchObject([{ title: 'Water again', version: 4 }]);
    expect(bodies(s, PUBLISH)).toEqual([{ version: 5, urgent: false }]);
    expect(bodies(s, PIN)).toEqual([{ version: 6 }]);
  });

  it('says that the changes are saved when only the publishing failed, and goes on from there', async () => {
    let answer = () => problem(409, 'NOTICE_URGENT_LIMIT', { retryAt: '2026-12-25T01:10:00Z' });
    const s = server({
      [CHANGE]: () => json({ ...draft(), manage: manage('DRAFT', { version: 5 }) }),
      [PUBLISH]: () => answer(),
    });
    await change(s);
    put('Title', 'Water again');
    await press('Publish');
    await confirm();
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'Your changes are saved, but the notice is not published.At most 3 Urgent notices in 24 hours. The next one is possible after 25-Dec-2026, 6:40 AM.',
    );
    answer = () => json(notice({ manage: manage('PUBLISHED') }));
    await press('Publish');
    await confirm();
    await waitFor(() => expect(router.push).toHaveBeenCalled());
    expect(s.count(CHANGE)).toBe(1);
    expect(bodies(s, PUBLISH)).toEqual([
      { version: 5, urgent: false },
      { version: 5, urgent: false },
    ]);
  });

  it('says that the notice is published when only the pin failed; this form is over then', async () => {
    const s = server({
      [PUBLISH]: () => json(notice({ manage: manage('PUBLISHED', { version: 5 }) })),
      [PIN]: () => problem(409, 'NOTICE_PIN_LIMIT'),
    });
    await change(s);
    await userEvent.click(screen.getByLabelText('Pin to the top'));
    await press('Publish');
    await confirm();
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'The notice is published, but it is not pinned.At most 3 notices can be pinned. Unpin one first.',
    );
    expect(screen.getByRole('button', { name: 'Publish' })).toBeDisabled();
    expect(screen.getByRole('link', { name: 'Open the notice again' })).toBeInTheDocument();
  });

  it('a last day that has passed stops the publishing at its field (AC-4.3), not the saving (R-9)', async () => {
    const s = server({
      [`GET ${NOTICE_URL}`]: () => json({ ...draft(), manage: manage('DRAFT', { showUntil: '2020-01-01' }) }),
      [CHANGE]: () => json(draft()),
    });
    await change(s);
    await press('Publish');
    expect(await screen.findByText(/^Choose a date from /)).toBeInTheDocument();
    expect(s.count('GET /api/v1/notices/audience')).toBe(0);
    await press('Save as draft');
    await waitFor(() => expect(bodies(s, CHANGE)).toMatchObject([{ showUntil: '2020-01-01' }]));
  });
});

describe('change a published notice (US-6)', () => {
  it('has "Save" only, no pin and no Urgent, and says that no message is sent (AC-4.7, 6.1, R-8)', async () => {
    const s = server({
      [`GET ${NOTICE_URL}`]: () => json(notice({ manage: manage('PUBLISHED') })),
      [CHANGE]: () => json(notice({ manage: manage('PUBLISHED', { version: 5 }) })),
    });
    await change(s);
    expect(screen.getByRole('heading', { name: 'Change notice' })).toBeInTheDocument();
    expect(screen.getByText('Everybody sees the change at once. No message is sent.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Publish as Urgent')).toBeNull();
    expect(screen.queryByLabelText('Pin to the top')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Publish' })).toBeNull();
    put('Title', 'Corrected');
    await press('Save');
    await waitFor(() => expect(bodies(s, CHANGE)).toMatchObject([{ title: 'Corrected', version: 4 }]));
    expect(Object.keys(bodies(s, CHANGE)[0] as object).sort()).toEqual(['category', 'text', 'title', 'version']);
  });

  it('a withdrawn notice cannot be changed (AC-6.5), an unknown one is not available', async () => {
    renderApp(<NoticeFormScreen id={NOTICE_ID} />, {
      fetch: server({ [`GET ${NOTICE_URL}`]: () => json(notice({ manage: manage('WITHDRAWN') })) }).fetch,
    });
    expect(await screen.findByText('A withdrawn notice cannot be changed. Write a new notice.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Title')).toBeNull();
    renderApp(<NoticeFormScreen id={NOTICE_ID} />, {
      fetch: server({ [`GET ${NOTICE_URL}`]: () => problem(404, 'NOT_FOUND') }).fetch,
    });
    expect(await screen.findByTestId('notice-gone')).toBeInTheDocument();
  });
});
