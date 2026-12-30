import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Share } from 'react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { DuesListScreen } from './DuesListScreen';
import { FlatAccountScreen } from './FlatAccountScreen';
import { account } from './paymentTestData';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: jest.fn() }) }));

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };

beforeEach(() => mockPush.mockClear());

/** The language of the screens below it. */
function Speak({ language }: { language: string }) {
  const { i18n } = useTranslation();
  useEffect(() => void i18n.changeLanguage(language), [i18n, language]);
  return null;
}

describe('dues list on the phone (S-27)', () => {
  it('shows each flat with what it owes and opens its account', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () =>
        json({
          items: [
            {
              flatId: 'f1',
              flatLabel: 'BL-101',
              primaryOwnerName: 'Asha Rao',
              totalDues: '7066.12',
              overdueAmount: '3175.00',
              daysOverdue: 19,
              oldestDueDate: '2027-01-16',
              advance: '0.00',
            },
          ],
          page: 0,
          size: 20,
          totalItems: 1,
          totalDues: '7066.12',
          totalOverdue: '3175.00',
          totalAdvance: '0.00',
        }),
    });
    await renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByText('BL-101');
    expect(screen.getByText('₹7,066.12')).toBeTruthy();
    expect(screen.getByTestId('dues-summary').props.children).toContain('₹3,175.00');
    await fireEvent.press(screen.getByTestId('due-f1'));
    expect(mockPush).toHaveBeenCalledWith('/dues/f1');
  });

  /** F-012 AC-6.4 on the phone (B-087, AC-B087.1) */
  it.each([
    ['en', 'Overdue dues (defaulters list)', 'Pending dues', /for the committee to decide/],
    ['hi', 'देय तिथि पार बकाया (बकायेदारों की सूची)', 'बकाया राशि', /यह समिति तय करती है/],
    ['mr', 'देय तारीख उलटलेली थकबाकी (थकबाकीदारांची यादी)', 'थकबाकी', /हे समिती ठरवते/],
  ])('says that it is the list of the overdue dues, in %s', async (language, title, all, note) => {
    const s = fakeServer({
      'GET /api/v1/me': () => json({ ...viewer, language }),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () => json({ items: [], page: 0, size: 20, totalItems: 0 }),
    });
    const { unmount } = await renderApp(
      <>
        <Speak language={language} />
        <DuesListScreen initial={{ view: 'DUES', overdueOnly: 'true' }} />
      </>,
      { fetch: s.fetch },
    );
    const heading = () => String(screen.getByTestId('list-title').props.children);
    await waitFor(() => expect(heading()).toBe(title));
    expect(screen.getByText(note)).toBeTruthy();
    // the advances are no defaulters list, whatever the other filters say
    await fireEvent.press(screen.getByTestId('filter-view-ADVANCE'));
    await waitFor(() => expect(heading()).toBe(all));
    expect(screen.queryByText(note)).toBeNull();
    await unmount();
  });

  it('shows the opening dues and the bills outstanding of each flat (AC-9.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () =>
        json({
          items: [
            {
              flatId: 'f1',
              flatLabel: 'BL-101',
              primaryOwnerName: 'Asha Rao',
              openingDues: '1000.00',
              billsOutstanding: '6066.12',
              totalDues: '7066.12',
              overdueAmount: '3175.00',
              daysOverdue: 19,
              oldestDueDate: '2027-01-16',
              advance: '0.00',
            },
          ],
          page: 0,
          size: 20,
          totalItems: 1,
          totalDues: '7066.12',
          totalOverdue: '3175.00',
          totalAdvance: '0.00',
        }),
    });
    await renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByTestId('due-parts-f1');
    expect(screen.getByTestId('dues-summary').props.children).toContain('Flats 1 · Dues ₹7,066.12, overdue ₹3,175.00');
    expect(screen.getByTestId('due-parts-f1').props.children.join('')).toBe(
      'Opening dues ₹1,000.00 · Bills outstanding ₹6,066.12',
    );
  });

  it('sorts by flat, total dues, overdue amount and days overdue, both ways; total dues highest first to begin with (AC-9.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () =>
        json({
          items: [],
          page: 0,
          size: 20,
          totalItems: 0,
          totalDues: '0.00',
          totalOverdue: '0.00',
          totalAdvance: '0.00',
        }),
    });
    await renderApp(<DuesListScreen />, { fetch: s.fetch });
    const sorts = () =>
      ((s.fetch as jest.Mock).mock.calls as [Request][])
        .map(([r]) => new URL(r.url))
        .filter((u) => u.pathname === '/api/v1/dues')
        .map((u) => u.searchParams.get('sort'));
    await waitFor(() => expect(sorts().at(-1)).toBe('totalDues,desc'));
    for (const key of ['flatLabel', 'totalDues', 'overdueAmount', 'daysOverdue']) {
      expect(screen.getByTestId('sort-' + key)).toBeTruthy();
    }
    await fireEvent.press(screen.getByTestId('sort-daysOverdue'));
    await waitFor(() => expect(sorts().at(-1)).toBe('daysOverdue,asc'));
    await fireEvent.press(screen.getByTestId('sort-daysOverdue'));
    await waitFor(() => expect(sorts().at(-1)).toBe('daysOverdue,desc'));
    await fireEvent.press(screen.getByTestId('sort-flatLabel'));
    await waitFor(() => expect(sorts().at(-1)).toBe('flatLabel,asc'));
  });
});

describe('reminder text on the phone (S-28; AC-17.1 to 17.3)', () => {
  const serve = (a = account()) =>
    fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/flat-accounts/f1': () => json(a) });

  it('shows the text in the chosen language, says HSP sends nothing and opens the share sheet', async () => {
    const share = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: serve().fetch });
    await fireEvent.press(await screen.findByTestId('reminder-open'));
    const text = screen.getByTestId('reminder-text').props.children as string;
    expect(text).toContain('Green Meadows Society');
    expect(text).toContain('BL-101');
    expect(text).toContain('₹2,337.50');
    expect(screen.getByText('HSP does not send this message. Copy it and send it yourself.')).toBeTruthy();
    await fireEvent.press(screen.getByLabelText('हिन्दी'));
    expect(screen.getByTestId('reminder-text').props.children).toContain('मेंटेनेंस बकाया');
    await fireEvent.press(screen.getByTestId('reminder-share'));
    expect(share).toHaveBeenCalledWith({ message: expect.stringContaining('मेंटेनेंस बकाया') });
    share.mockRestore();
  });

  it('is not offered for a flat without dues', async () => {
    await renderApp(<FlatAccountScreen flatId="f1" />, {
      fetch: serve(account({ dues: [], totalDues: '0.00', daysOverdue: 0 })).fetch,
    });
    await screen.findByText('Account of flat BL-101');
    expect(screen.queryByTestId('reminder-open')).toBeNull();
  });
});

describe('last reminder on the phone flat account (F-010)', () => {
  it('shows the last reminder line only when one went', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flat-accounts/f1': () =>
        json(account({ lastReminder: { at: '2026-12-10T07:00:00Z', recipients: 1 } })),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByText('10-Dec-2026, 12:30 PM, 1 person')).toBeTruthy();
  });
});
