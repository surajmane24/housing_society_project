import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { DuesListScreen } from './DuesListScreen';

const remind = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW', 'DUES_REMIND'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };
const list = () =>
  json({
    items: [{ flatId: 'f1', flatLabel: 'BL-101', totalDues: '100.00', overdueAmount: '100.00', advance: '0.00' }],
    page: 0,
    size: 20,
    totalItems: 1,
    totalDues: '100.00',
    totalOverdue: '100.00',
    totalAdvance: '0.00',
  });
const base = (me: unknown) => ({
  'GET /api/v1/me': () => json(me),
  'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
  'GET /api/v1/dues': list,
});
const counts = { flatsInList: 42, flatsToRemind: 38, skipped: { remindedRecently: 3, nobodyToNotify: 1 }, people: 61 };

const open = async () => {
  await userEvent.click(await screen.findByRole('button', { name: 'Send reminders' }));
  return screen.findByRole('alertdialog');
};

describe('send reminders to the flats of the dues list (S-41; F-010 US-15)', () => {
  it('counts the list with its filters, sends once and lists the flats skipped with the reason', async () => {
    const s = fakeServer({
      ...base(remind),
      'POST /api/v1/dues/reminders/preview': () => json(counts),
      'POST /api/v1/dues/reminders': () =>
        json({
          flatsReminded: 38,
          people: 61,
          skipped: [
            { flatId: 'f7', flatLabel: 'A-107', reason: 'REMINDED_RECENTLY' },
            { flatId: 'f9', flatLabel: 'A-109', reason: 'NOBODY' },
          ],
        }),
    });
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open the account of BL-101' });
    await userEvent.selectOptions(screen.getByLabelText('Overdue only'), 'true');
    const box = await open();
    const c = await within(box).findByTestId('bulk-reminder-counts');
    expect(c).toHaveTextContent('Flats in the list: 42');
    expect(c).toHaveTextContent('Flats to remind: 38');
    expect(c).toHaveTextContent('Skipped, reminded in the last 24 hours: 3');
    expect(c).toHaveTextContent('Skipped, nobody to notify: 1');
    expect(c).toHaveTextContent('People: 61');
    const previewBody = s.calls.find((x) => x.key === 'POST /api/v1/dues/reminders/preview')?.body;
    expect(previewBody).toEqual({ overdueOnly: true });

    await userEvent.click(within(box).getByRole('button', { name: 'Send reminders' }));
    const result = await within(box).findByTestId('bulk-reminder-result');
    expect(result).toHaveTextContent('Flats reminded: 38');
    expect(within(result).getByTestId('bulk-reminder-skipped')).toHaveTextContent(
      'A-107 — reminded in the last 24 hours',
    );
    expect(within(result).getByTestId('bulk-reminder-skipped')).toHaveTextContent('A-109 — nobody to notify');
    expect(within(box).queryByRole('button', { name: 'Send reminders' })).not.toBeInTheDocument();
    const sent = s.calls.filter((x) => x.key === 'POST /api/v1/dues/reminders');
    expect(sent).toHaveLength(1);
    expect(sent[0]!.body).toMatchObject({ overdueOnly: true, requestKey: expect.stringMatching(/^[0-9a-f-]{36}$/) });
  });

  it('a double click sends one request and shows its result; a refusal can be tried again (B-004)', async () => {
    let answers = 0;
    const s = fakeServer({
      ...base(remind),
      'POST /api/v1/dues/reminders/preview': () => json(counts),
      'POST /api/v1/dues/reminders': () =>
        ++answers === 1 ? problem(409, 'REMINDERS_BUSY') : json({ flatsReminded: 38, people: 61, skipped: [] }),
    });
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    const box = await open();
    const confirm = await within(box).findByRole('button', { name: 'Send reminders' });
    await within(box).findByTestId('bulk-reminder-counts');
    const sent = () => s.calls.filter((x) => x.key === 'POST /api/v1/dues/reminders');
    act(() => {
      confirm.click();
      confirm.click();
    });
    expect(await within(box).findByRole('alert')).toHaveTextContent('Reminders are being sent, try again in a minute.');
    expect(sent()).toHaveLength(1);
    await userEvent.click(within(box).getByRole('button', { name: 'Send reminders' }));
    expect(await within(box).findByTestId('bulk-reminder-result')).toHaveTextContent('Flats reminded: 38');
    expect(sent()).toHaveLength(2);
  });

  it('more than 500 flats: asks to narrow the list and cannot send', async () => {
    const s = fakeServer({
      ...base(remind),
      'POST /api/v1/dues/reminders/preview': () => problem(422, 'TOO_MANY_FLATS', { max: 500 }),
    });
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    const box = await open();
    expect(await within(box).findByRole('alert')).toHaveTextContent('Narrow the list to 500 flats or fewer.');
    expect(within(box).getByRole('button', { name: 'Send reminders' })).toBeDisabled();
  });

  it('nothing to remind: says so and cannot send', async () => {
    const s = fakeServer({
      ...base(remind),
      'POST /api/v1/dues/reminders/preview': () =>
        json({ flatsInList: 2, flatsToRemind: 0, skipped: { remindedRecently: 2, nobodyToNotify: 0 }, people: 0 }),
    });
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    const box = await open();
    expect(await within(box).findByText('No flat in this list can get a reminder now.')).toBeInTheDocument();
    expect(within(box).getByRole('button', { name: 'Send reminders' })).toBeDisabled();
  });

  it('is not offered without DUES_REMIND, nor on the advance view', async () => {
    const s = fakeServer(base(viewer));
    const first = renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open the account of BL-101' });
    expect(screen.queryByRole('button', { name: 'Send reminders' })).not.toBeInTheDocument();
    first.unmount();
    const t = fakeServer(base(remind));
    renderApp(<DuesListScreen />, { fetch: t.fetch });
    expect(await screen.findByRole('button', { name: 'Send reminders' })).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'ADVANCE');
    expect(screen.queryByRole('button', { name: 'Send reminders' })).not.toBeInTheDocument();
  });
});
