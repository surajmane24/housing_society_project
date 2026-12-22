import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { Button } from '@/components/ui/button';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { account } from './paymentTestData';
import { FlatAccountScreen } from './FlatAccountScreen';
import { SendReminderDialog } from './SendReminderDialog';

const remind = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW', 'DUES_REMIND'] };
const noRemind = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const TEXT =
  'Green Meadows Society: flat BL-101 has dues of ₹2,337.50, of which ₹1,537.50 is overdue since 01-Dec-2026. Please pay soon.';

const preview = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  totalDues: '2337.50',
  overdueAmount: '1537.50',
  oldestDueDate: '2026-12-01',
  recipients: [
    {
      name: 'Asha Rao',
      relation: 'OWNER',
      inApp: true,
      push: { willSend: true, reason: null },
      email: { willSend: false, reason: 'NO_CONFIRMED_EMAIL' },
    },
    {
      name: 'Ravi <b>Kumar</b>',
      relation: 'TENANT',
      inApp: true,
      push: { willSend: false, reason: 'NO_DEVICE' },
      email: { willSend: true, reason: null },
    },
  ],
  textEn: TEXT,
  lastReminder: null,
  canSend: true,
  blockedReason: null,
  nextAllowedAt: null,
  ...extra,
});

const open = async () => {
  await userEvent.click(screen.getByRole('button', { name: 'Send reminder' }));
  return screen.findByRole('alertdialog');
};

const dialog = (fetch: typeof globalThis.fetch) =>
  renderApp(<SendReminderDialog flatId="f1" flatLabel="BL-101" trigger={<Button>Send reminder</Button>} />, { fetch });

describe('send reminder to one flat (S-40; F-010 US-14)', () => {
  it('shows who gets it on which channel and why not, the English text, the note and "Last reminder: none"', async () => {
    const s = fakeServer({ 'GET /api/v1/flat-accounts/f1/reminder': () => json(preview()) });
    dialog(s.fetch);
    const box = await open();
    expect(await within(box).findByTestId('reminder-figures')).toHaveTextContent('Dues ₹2,337.50 · overdue ₹1,537.50');
    const people = within(box).getByTestId('reminder-recipients');
    expect(people).toHaveTextContent('Asha Rao');
    expect(people).toHaveTextContent('Owner');
    expect(people).toHaveTextContent('inbox · push · e-mail (no confirmed e-mail)');
    expect(people).toHaveTextContent('Tenant');
    expect(people).toHaveTextContent('inbox · push (no phone registered) · e-mail');
    // a hostile name stays text
    expect(within(people).getByText('Ravi <b>Kumar</b>')).toBeInTheDocument();
    expect(within(box).getByTestId('reminder-text-en')).toHaveTextContent(TEXT);
    expect(
      within(box).getByText('Each person gets it in their own language, with the amounts they can see'),
    ).toBeInTheDocument();
    expect(within(box).getByTestId('reminder-last')).toHaveTextContent('Last reminder: none');
  });

  it('sends once with the key of this opening, says "Reminder sent to 2 people", and a new opening uses a new key', async () => {
    const s = fakeServer({
      'GET /api/v1/flat-accounts/f1/reminder': () => json(preview()),
      'POST /api/v1/flat-accounts/f1/reminder': () => json({ recipients: 2, sentAt: '2026-12-21T05:00:00Z' }),
    });
    dialog(s.fetch);
    let box = await open();
    await within(box).findByTestId('reminder-recipients');
    await userEvent.click(within(box).getByRole('button', { name: 'Send reminder' }));
    expect(await within(box).findByTestId('reminder-sent')).toHaveTextContent('Reminder sent to 2 people');
    expect(within(box).queryByRole('button', { name: 'Send reminder' })).not.toBeInTheDocument();
    await userEvent.click(within(box).getByRole('button', { name: 'Cancel' }));
    box = await open();
    await within(box).findByTestId('reminder-recipients');
    await userEvent.click(within(box).getByRole('button', { name: 'Send reminder' }));
    await within(box).findByTestId('reminder-sent');
    const keys = s.calls
      .filter((c) => c.key === 'POST /api/v1/flat-accounts/f1/reminder')
      .map((c) => (c.body as { requestKey: string }).requestKey);
    expect(keys).toHaveLength(2);
    expect(keys[0]).toMatch(/^[0-9a-f-]{36}$/);
    expect(keys[0]).not.toBe(keys[1]);
  });

  it('cannot send within 24 hours and says when it can, with the last reminder', async () => {
    const s = fakeServer({
      'GET /api/v1/flat-accounts/f1/reminder': () =>
        json(
          preview({
            canSend: false,
            blockedReason: 'REMINDED_RECENTLY',
            lastReminder: { at: '2026-12-21T04:30:00Z', recipients: 2 },
            nextAllowedAt: '2026-12-22T04:30:00Z',
          }),
        ),
    });
    dialog(s.fetch);
    const box = await open();
    expect(await within(box).findByRole('alert')).toHaveTextContent(
      /Last reminder sent 21-Dec-2026.*; you can send again after 22-Dec-2026/,
    );
    expect(within(box).getByTestId('reminder-last')).toHaveTextContent(/Last reminder: 21-Dec-2026.*, 2 people/);
    expect(within(box).getByRole('button', { name: 'Send reminder' })).toBeDisabled();
  });

  it('nobody to notify: points to "Reminder text"; no dues: says so; both disabled', async () => {
    let body = preview({ canSend: false, blockedReason: 'NOBODY', recipients: [] });
    const s = fakeServer({ 'GET /api/v1/flat-accounts/f1/reminder': () => json(body) });
    const first = dialog(s.fetch);
    let box = await open();
    expect(await within(box).findByRole('alert')).toHaveTextContent(
      'Nobody in this flat can receive HSP messages. Use Reminder text.',
    );
    expect(within(box).getByRole('button', { name: 'Send reminder' })).toBeDisabled();
    first.unmount();
    body = preview({ canSend: false, blockedReason: 'NO_DUES', totalDues: '0.00', overdueAmount: '0.00' });
    dialog(s.fetch);
    box = await open();
    expect(await within(box).findByRole('alert')).toHaveTextContent('This flat has no dues.');
    expect(within(box).getByRole('button', { name: 'Send reminder' })).toBeDisabled();
  });

  it('someone else sent one meanwhile (429): shows the fresh preview with the 24-hour rule, no error code', async () => {
    let calls = 0;
    const s = fakeServer({
      'GET /api/v1/flat-accounts/f1/reminder': () =>
        json(
          ++calls === 1
            ? preview()
            : preview({
                canSend: false,
                blockedReason: 'REMINDED_RECENTLY',
                lastReminder: { at: '2026-12-21T04:30:00Z', recipients: 2 },
                nextAllowedAt: '2026-12-22T04:30:00Z',
              }),
        ),
      'POST /api/v1/flat-accounts/f1/reminder': () =>
        problem(429, 'RATE_LIMITED', { reason: 'REMINDED_RECENTLY', retryAfterSeconds: 80000 }),
    });
    dialog(s.fetch);
    const box = await open();
    await within(box).findByTestId('reminder-recipients');
    await userEvent.click(within(box).getByRole('button', { name: 'Send reminder' }));
    expect(await within(box).findByText(/you can send again after/)).toBeInTheDocument();
    expect(within(box).queryByText(/new code/)).not.toBeInTheDocument();
    expect(within(box).getByRole('button', { name: 'Send reminder' })).toBeDisabled();
  });

  it('T-END (tester 12.5 no. 2): a wider dialog; name and relation on one line, each channel in one piece on wide screens', async () => {
    const s = fakeServer({ 'GET /api/v1/flat-accounts/f1/reminder': () => json(preview()) });
    dialog(s.fetch);
    const box = await open();
    await within(box).findByTestId('reminder-recipients');
    expect(box.className).toContain('sm:max-w-xl');
    const rows = within(box).getAllByTestId('reminder-recipient');
    expect(rows).toHaveLength(2);
    const [nameLine, channelLine] = Array.from(rows[0]!.children);
    expect(nameLine).toHaveTextContent('Asha RaoOwner');
    expect(channelLine).toHaveTextContent('inbox · push · e-mail (no confirmed e-mail)');
    const pieces = Array.from(channelLine!.querySelectorAll('.sm\\:whitespace-nowrap')).map((p) => p.textContent);
    expect(pieces).toEqual(['inbox', 'push', 'e-mail (no confirmed e-mail)']);
  });
});

describe('the flat account shows "Send reminder" only to DUES_REMIND (AC-14.1)', () => {
  it('with the permission, next to "Reminder text"; without it, only "Reminder text"', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(remind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    const first = renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByRole('button', { name: 'Send reminder' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Reminder text' })).toBeInTheDocument();
    first.unmount();
    const t = fakeServer({
      'GET /api/v1/me': () => json(noRemind),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: t.fetch });
    expect(await screen.findByRole('button', { name: 'Reminder text' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Send reminder' })).not.toBeInTheDocument();
  });
});
