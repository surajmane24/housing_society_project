import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp, router } from '@/test/renderApp';
import { NoticeScreen } from './NoticeScreen';
import { draft, HOSTILE, manage, manager, notice, NOTICE_ID, NOTICE_URL, owner } from './noticeTestData';

type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
const server = (n: () => Response, routes: Routes = {}, me: object = manager) =>
  fakeServer({
    'GET /api/v1/me': () => json(me),
    'GET /api/v1/notices/audience': () => json({ recipients: 410, urgentLeft: 3, urgentNextAt: null }),
    [`GET ${NOTICE_URL}`]: n,
    ...routes,
  });
const open = (s: { fetch: typeof fetch }) => renderApp(<NoticeScreen id={NOTICE_ID} />, { fetch: s.fetch });
const button = (name: string) => screen.findByRole('button', { name });
const bodies = (s: ReturnType<typeof server>, key: string) => s.calls.filter((c) => c.key === key).map((c) => c.body);

describe('one notice for a reader (S-51; F-008 US-9)', () => {
  it('shows category, title, who and when, "Updated", the text, and that the committee can see the opening', async () => {
    open(server(() => json(notice({ urgent: true, pinned: true, updatedAt: '2026-12-24T14:35:00Z' })), {}, owner));
    expect(await screen.findByTestId('notice-title')).toHaveTextContent('Water supply shut on 26 December');
    expect(screen.getByTestId('notice-category')).toHaveTextContent('Water and electricity');
    expect(screen.getByTestId('notice-marks')).toHaveTextContent('UrgentPinned');
    await waitFor(() =>
      expect(screen.getByTestId('notice-line')).toHaveTextContent(
        'From the committee of Green Meadows Society · 24-Dec-2026, 6:40 PM · Updated 24-Dec-2026, 8:05 PM',
      ),
    );
    expect(screen.getByText('The committee can see that you opened this notice.')).toBeInTheDocument();
  });

  it('shows every typed character with its line breaks: no element, no link (AC-9.1, 9.2)', async () => {
    open(server(() => json(notice({ title: '<script>alert(1)</script>', text: HOSTILE })), {}, owner));
    const text = await screen.findByTestId('notice-text');
    expect(text.textContent).toBe(HOSTILE);
    expect(text.childElementCount).toBe(0);
    expect(text).toHaveClass('whitespace-pre-wrap');
    expect(screen.getByTestId('notice-title').textContent).toBe('<script>alert(1)</script>');
    expect(document.querySelector('script, b, img')).toBeNull();
    expect(screen.getAllByRole('link').map((a) => a.getAttribute('href'))).toEqual(['/notices']);
  });

  it('a reader sees no status, no history, no name and no button (AC-9.3, 11.6)', async () => {
    const s = server(() => json(notice()), {}, owner);
    open(s);
    await screen.findByTestId('notice-title');
    expect(screen.queryByTestId('notice-managers')).toBeNull();
    expect(screen.queryAllByRole('button')).toEqual([]);
    expect(document.body).not.toHaveTextContent('Asha Patil');
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('reads') || k.includes('audience'))).toEqual([]);
  });

  it('a notice that is withdrawn, expired or unknown "is no longer available", without any data of it (AC-6.6, 10.5)', async () => {
    open(server(() => problem(404, 'NOT_FOUND'), {}, owner));
    expect(await screen.findByTestId('notice-gone')).toHaveTextContent('This is no longer available');
    expect(screen.queryByTestId('notice-text')).toBeNull();
    expect(screen.getByRole('link', { name: 'Back to notices' })).toHaveAttribute('href', '/notices');
  });

  it('a notice that is withdrawn while it is open leaves the page with the next request (AC-10.9)', async () => {
    let answer = () => json(notice());
    open(server(() => answer(), {}, owner));
    await screen.findByTestId('notice-text');
    answer = () => problem(404, 'NOT_FOUND');
    window.dispatchEvent(new Event('visibilitychange'));
    expect(await screen.findByTestId('notice-gone')).toBeInTheDocument();
    expect(screen.queryByTestId('notice-text')).toBeNull();
  });

  it('a person without a flat reads the text of AC-10.4', async () => {
    open(server(() => problem(403, 'NOTICES_NOT_LINKED'), {}, owner));
    expect(await screen.findByTestId('notices-not-linked')).toBeInTheDocument();
    expect(screen.queryByTestId('notice-gone')).toBeNull();
  });
});

describe('one notice for a manager (AC-7.3)', () => {
  it('shows the status, "Show until" and the whole history with the reason, and no action when it is withdrawn (AC-6.5)', async () => {
    const at = '2026-12-24T14:35:00Z';
    const by = { memberId: 'm2', name: 'Ravi Kulkarni' };
    const m = manage('WITHDRAWN', {
      showUntil: '2026-12-26',
      changedBy: by,
      changedAt: at,
      withdrawnBy: by,
      withdrawnAt: at,
      withdrawReason: '<b>wrong day</b>',
    });
    open(server(() => json(notice({ manage: m }))));
    const text = async (id: string) => (await screen.findByTestId(`notice-${id}`)).textContent;
    expect(await text('state')).toBe('Withdrawn');
    expect(await text('showUntil')).toBe('26-Dec-2026');
    expect(await text('created')).toBe('Asha Patil, 24-Dec-2026, 6:10 PM');
    expect(await text('published')).toBe('Asha Patil, 24-Dec-2026, 6:40 PM');
    expect(await text('changed')).toBe('Ravi Kulkarni, 24-Dec-2026, 8:05 PM');
    expect(await text('withdrawn')).toBe('Ravi Kulkarni, 24-Dec-2026, 8:05 PM');
    expect(await text('withdrawReason')).toBe('<b>wrong day</b>');
    expect(screen.queryAllByRole('button')).toEqual([]);
    expect(screen.queryByRole('link', { name: 'Change' })).toBeNull();
  });

  const SUMMARY = `GET ${NOTICE_URL}/reads/summary`;
  const summary = () => json({ readers: 410, read: 132, readBeforeUpdate: 14, flats: 120, flatsRead: 96 });

  it.each(['PUBLISHED', 'EXPIRED', 'WITHDRAWN'] as const)(
    '%s: says how many people and flats have read it, with the way to the list (AC-11.1, 11.3)',
    async (state) => {
      open(server(() => json(notice({ manage: manage(state) })), { [SUMMARY]: summary }));
      expect(await screen.findByTestId('read-line')).toHaveTextContent(
        'Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)',
      );
      expect(screen.getByRole('link', { name: 'Read receipts' })).toHaveAttribute(
        'href',
        `/notices/${NOTICE_ID}/reads`,
      );
    },
  );

  it.each([
    ['a draft', draft(), manager],
    [
      'a person without NOTICE_READS_VIEW',
      notice({ manage: manage('PUBLISHED') }),
      { ...manager, permissions: manager.permissions.filter((p) => p !== 'NOTICE_READS_VIEW') },
    ],
  ])('%s: no numbers, and none are asked for (AC-11.6, 11.7)', async (_what, n, me) => {
    const s = server(() => json(n), { [SUMMARY]: summary }, me);
    open(s);
    await screen.findByTestId('notice-managers');
    await screen.findByText(/Green Meadows Society/);
    expect(screen.queryByRole('link', { name: 'Read receipts' })).toBeNull();
    expect(s.count(SUMMARY)).toBe(0);
  });

  it.each([
    ['DRAFT', ['Publish', 'Change', 'Delete draft']],
    ['PUBLISHED', ['Change', 'Pin', 'Read receipts', 'Withdraw']],
    ['EXPIRED', ['Change', 'Read receipts', 'Withdraw']],
  ] as const)('%s offers %j', async (state, names) => {
    open(server(() => json(state === 'DRAFT' ? draft() : notice({ manage: manage(state) }))));
    const block = within(await screen.findByTestId('notice-managers'));
    const shown = [...block.queryAllByRole('button'), ...block.queryAllByRole('link')].map((b) => b.textContent);
    expect(shown.sort()).toEqual([...names].sort());
  });

  it('pins with the version that was seen, and says why a fourth pin is refused (AC-5.1, 5.2)', async () => {
    const s = server(() => json(notice({ manage: manage('PUBLISHED') })), {
      [`POST ${NOTICE_URL}/pin`]: () => problem(409, 'NOTICE_PIN_LIMIT'),
    });
    open(s);
    await userEvent.click(await button('Pin'));
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'At most 3 notices can be pinned. Unpin one first.',
    );
    expect(bodies(s, `POST ${NOTICE_URL}/pin`)).toEqual([{ version: 4 }]);
  });

  it('unpins (AC-5.3)', async () => {
    let pinned = true;
    const now = () => {
      const m = manage('PUBLISHED');
      return json(notice({ pinned, manage: { ...m, actions: { ...m.actions, pin: !pinned, unpin: pinned } } }));
    };
    const s = server(now, {
      [`POST ${NOTICE_URL}/unpin`]: () => {
        pinned = false;
        return now();
      },
    });
    open(s);
    await userEvent.click(await button('Unpin'));
    expect(await button('Pin')).toBeInTheDocument();
    expect(screen.queryByTestId('notice-marks')).toBeNull();
  });

  it('withdraws only with a reason of 5 characters without the spaces, any kind of them (AC-6.4)', async () => {
    let state: 'PUBLISHED' | 'WITHDRAWN' = 'PUBLISHED';
    const s = server(() => json(notice({ manage: manage(state) })), {
      [`POST ${NOTICE_URL}/withdraw`]: () => {
        state = 'WITHDRAWN';
        return json(notice({ manage: manage('WITHDRAWN') }));
      },
    });
    open(s);
    await userEvent.click(await button('Withdraw'));
    const dialog = within(await screen.findByRole('alertdialog'));
    await userEvent.type(dialog.getByLabelText('Reason (5 to 200 characters)'), '\u00a0ab\u00a0\u3000');
    await userEvent.click(dialog.getByRole('button', { name: 'Withdraw' }));
    expect(await dialog.findByText('This text is too long or too short')).toBeInTheDocument();
    expect(s.count(`POST ${NOTICE_URL}/withdraw`)).toBe(0);
    await userEvent.type(dialog.getByLabelText('Reason (5 to 200 characters)'), 'wrong day');
    await userEvent.click(dialog.getByRole('button', { name: 'Withdraw' }));
    await waitFor(() => expect(screen.getByTestId('notice-state')).toHaveTextContent('Withdrawn'));
    expect(bodies(s, `POST ${NOTICE_URL}/withdraw`)).toEqual([{ version: 4, reason: 'ab\u00a0\u3000wrong day' }]);
  });

  it('a withdrawal after somebody else changed the notice closes the dialog and says so on the page (AC-6.8)', async () => {
    const s = server(() => json(notice({ manage: manage('PUBLISHED') })), {
      [`POST ${NOTICE_URL}/withdraw`]: () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    open(s);
    await userEvent.click(await button('Withdraw'));
    const dialog = within(await screen.findByRole('alertdialog'));
    await userEvent.type(dialog.getByLabelText('Reason (5 to 200 characters)'), 'wrong day');
    await userEvent.click(dialog.getByRole('button', { name: 'Withdraw' }));
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'This notice was changed by someone else. Please open it again.',
    );
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('deletes a draft after a question and goes to the list (AC-2.6)', async () => {
    const s = server(() => json(draft()), { [`DELETE ${NOTICE_URL}`]: () => new Response(null, { status: 204 }) });
    router.push.mockClear();
    open(s);
    await userEvent.click(await button('Delete draft'));
    expect(s.count(`DELETE ${NOTICE_URL}`)).toBe(0);
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete draft' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/notices/all'));
  });
});

describe('publishing a draft from its page', () => {
  const PUBLISH = `POST ${NOTICE_URL}/publish`;

  it('asks with the number of people who get the message, and says that no second message is sent (AC-4.1, Q21)', async () => {
    const s = server(() => json(draft()), { [PUBLISH]: () => json(notice({ manage: manage('PUBLISHED') })) });
    open(s);
    await userEvent.click(await button('Publish'));
    const dialog = await screen.findByRole('alertdialog');
    expect(dialog).toHaveTextContent(
      'This notice will be shown to 410 people of Green Meadows Society, and they get a message. You can correct the notice later, but no second message is sent.',
    );
    expect(s.count(PUBLISH)).toBe(0);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Publish' }));
    await waitFor(() => expect(bodies(s, PUBLISH)).toEqual([{ version: 4, urgent: false }]));
  });

  it('"Go back" publishes nothing', async () => {
    const s = server(() => json(draft()));
    open(s);
    await userEvent.click(await button('Publish'));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Go back' }));
    expect(s.count(PUBLISH)).toBe(0);
  });

  it('Urgent has its own question (AC-4.5)', async () => {
    const s = server(() => json(draft()), { [PUBLISH]: () => json(notice({ urgent: true })) });
    open(s);
    await userEvent.click(await screen.findByLabelText('Publish as Urgent'));
    await userEvent.click(await button('Publish'));
    const dialog = await screen.findByRole('alertdialog');
    expect(dialog).toHaveTextContent(
      'Urgent: 410 people get a push message at once, also at night and also when they switched off push messages for notices.',
    );
    await userEvent.click(within(dialog).getByRole('button', { name: 'Publish' }));
    await waitFor(() => expect(bodies(s, PUBLISH)).toEqual([{ version: 4, urgent: true }]));
  });

  it('says from when the next Urgent notice is possible, and still publishes without the mark (AC-4.6)', async () => {
    const s = server(() => json(draft()), {
      'GET /api/v1/notices/audience': () =>
        json({ recipients: 1, urgentLeft: 0, urgentNextAt: '2026-12-25T01:10:00Z' }),
    });
    open(s);
    await userEvent.click(await screen.findByLabelText('Publish as Urgent'));
    await userEvent.click(await button('Publish'));
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(
      'At most 3 Urgent notices in 24 hours. The next one is possible after 25-Dec-2026, 6:40 AM.',
    );
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await userEvent.click(screen.getByLabelText('Publish as Urgent'));
    await userEvent.click(await button('Publish'));
    expect(await screen.findByRole('alertdialog')).toHaveTextContent('shown to 1 person of');
  });

  it('names the field when the last day has passed meanwhile, and says when somebody else published it (AC-4.3, 4.4)', async () => {
    let answer = () =>
      problem(400, 'VALIDATION_FAILED', {
        fieldErrors: [{ field: 'showUntil', messageKey: 'validation.dateRange', message: 'x' }],
      });
    open(server(() => json(draft()), { [PUBLISH]: () => answer() }));
    const publish = async () => {
      await userEvent.click(await button('Publish'));
      await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Publish' }));
    };
    await publish();
    expect(await screen.findByTestId('notice-failure')).toHaveTextContent(/^Show until: Choose a date from /);
    answer = () => problem(409, 'NOTICE_ALREADY_PUBLISHED');
    await publish();
    await waitFor(() =>
      expect(screen.getByTestId('notice-failure')).toHaveTextContent('This notice is already published.'),
    );
  });
});
