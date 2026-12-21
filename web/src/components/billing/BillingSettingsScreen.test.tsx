import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { BillingSettingsScreen } from './BillingSettingsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const defaults = {
  autoBilling: false,
  billDay: 1,
  dueDays: 15,
  billNote: '',
  billsExist: false,
  firstOpenMonth: '2026-12',
  activeHeadCount: 0,
};

describe('billing settings (S-19, AC-4.1 to 4.6)', () => {
  it('shows the defaults when nothing was ever saved', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/billing-settings': () => json(defaults) });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    expect(await screen.findByLabelText(/Bill day of the month/)).toHaveValue('1');
    expect(screen.getByLabelText(/Days to pay/)).toHaveValue('15');
    expect(screen.getByLabelText('First billing month')).toHaveValue('');
    expect(await screen.findByRole('link', { name: 'Charge heads' })).toBeInTheDocument();
  });

  it('refuses a bill day of 29 next to the field and sends nothing', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/billing-settings': () => json(defaults) });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const day = await screen.findByLabelText(/Bill day of the month/);
    await userEvent.clear(day);
    await userEvent.type(day, '29');
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('This number is too large')).toBeInTheDocument();
    expect(s.count('PUT /api/v1/billing-settings')).toBe(0);
  });

  it('saves with the note lines and no version when never saved, then says so', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json(defaults),
      'PUT /api/v1/billing-settings': () => json({ ...defaults, billNote: 'a\nb', version: 0 }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const note = await screen.findByLabelText('Note on every bill');
    await userEvent.type(note, 'a{Enter}b');
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('The billing settings are saved.')).toBeInTheDocument();
    const body = s.calls.find((c) => c.key === 'PUT /api/v1/billing-settings')!.body as Record<string, unknown>;
    expect(body).toMatchObject({
      billDay: 1,
      dueDays: 15,
      billNote: 'a\nb',
      autoBilling: false,
      firstBillingMonth: null,
    });
    expect(body).not.toHaveProperty('version');
  });

  it('locks the first month once bills exist and says why', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () =>
        json({ ...defaults, billsExist: true, firstBillingMonth: '2026-12', version: 2 }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const month = await screen.findByLabelText('First billing month');
    expect(month).toBeDisabled();
    expect(screen.getByText('Bills exist, so the first month cannot be changed.')).toBeInTheDocument();
  });

  it('lists what is missing when automatic billing cannot be switched on', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json({ ...defaults, version: 1 }),
      'PUT /api/v1/billing-settings': () =>
        problem(409, 'BILLING_NOT_READY', { missing: ['FIRST_BILLING_MONTH', 'ACTIVE_HEAD'] }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByLabelText(/Make the bills automatically/));
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('the first billing month')).toBeInTheDocument();
    expect(screen.getByText('at least one active charge head')).toBeInTheDocument();
  });

  it('on a conflict shows the current values from the server and a message', async () => {
    let version = 1;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json({ ...defaults, version, billDay: version === 1 ? 1 : 5 }),
      'PUT /api/v1/billing-settings': () => {
        version = 2;
        return problem(409, 'CONCURRENT_MODIFICATION');
      },
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText(/Somebody else changed the settings/)).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText(/Bill day of the month/)).toHaveValue('5'));
  });

  describe('late fee (F-005 US-10)', () => {
    it('is off at first, with no rate field', async () => {
      const s = fakeServer({
        'GET /api/v1/me': () => json(admin),
        'GET /api/v1/billing-settings': () => json(defaults),
      });
      renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
      expect(await screen.findByLabelText('Late fee')).toHaveValue('OFF');
      expect(screen.queryByLabelText(/Interest rate/)).not.toBeInTheDocument();
      expect(
        screen.getByText(/Earlier bills made with a late fee keep their rule until they are paid/),
      ).toBeInTheDocument();
    });

    it('proposes 12.00 with the auditor hint, and sends the interest rule with the grace days', async () => {
      const s = fakeServer({
        'GET /api/v1/me': () => json(admin),
        'GET /api/v1/billing-settings': () => json(defaults),
        'PUT /api/v1/billing-settings': () => json({ ...defaults, version: 0 }),
      });
      renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
      await userEvent.selectOptions(await screen.findByLabelText('Late fee'), 'SIMPLE_INTEREST');
      expect(screen.getByLabelText(/Interest rate/)).toHaveValue('12.00');
      expect(screen.getByText(/ask your auditor/)).toBeInTheDocument();
      await userEvent.clear(screen.getByLabelText(/Grace days/));
      await userEvent.type(screen.getByLabelText(/Grace days/), '5');
      await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
      await screen.findByText('The billing settings are saved.');
      expect(s.calls.find((c) => c.key === 'PUT /api/v1/billing-settings')!.body).toMatchObject({
        lateFee: { method: 'SIMPLE_INTEREST', rate: '12.00', graceDays: 5 },
      });
    });

    it('sends the fixed amount, and refuses 0.99 and 5000.01 next to the field', async () => {
      const s = fakeServer({
        'GET /api/v1/me': () => json(admin),
        'GET /api/v1/billing-settings': () =>
          json({ ...defaults, lateFee: { method: 'FIXED_AMOUNT', amount: '100.00', graceDays: 0 } }),
        'PUT /api/v1/billing-settings': () => json({ ...defaults, version: 0 }),
      });
      renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
      const amount = await screen.findByLabelText(/Amount for each late bill/);
      expect(amount).toHaveValue('100.00');
      for (const bad of ['0.99', '5000.01']) {
        await userEvent.clear(amount);
        await userEvent.type(amount, bad);
        await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
        expect(await screen.findByText('Enter an amount from 1.00 to 5,000.00 rupees')).toBeInTheDocument();
      }
      expect(s.count('PUT /api/v1/billing-settings')).toBe(0);
      await userEvent.clear(amount);
      await userEvent.type(amount, '5000.00');
      await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
      await screen.findByText('The billing settings are saved.');
      expect(s.calls.find((c) => c.key === 'PUT /api/v1/billing-settings')!.body).toMatchObject({
        lateFee: { method: 'FIXED_AMOUNT', amount: '5000.00', graceDays: 0 },
      });
    });

    it('shows a field error of the server on the rate', async () => {
      const s = fakeServer({
        'GET /api/v1/me': () => json(admin),
        'GET /api/v1/billing-settings': () =>
          json({ ...defaults, lateFee: { method: 'SIMPLE_INTEREST', rate: '12.00', graceDays: 0 } }),
        'PUT /api/v1/billing-settings': () =>
          json(
            {
              type: 'about:blank',
              title: 'x',
              status: 400,
              code: 'VALIDATION_FAILED',
              fieldErrors: [{ field: 'lateFee.rate', message: 'Rate is out of range' }],
            },
            400,
          ),
      });
      renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
      await userEvent.click(await screen.findByRole('button', { name: 'Save settings' }));
      expect(await screen.findByText('Rate is out of range')).toBeInTheDocument();
    });
  });
});

describe('billing settings with "Reminders and notifications" (F-010 S-38, AC-11.3)', () => {
  const notifications = {
    autoDuesReminders: false,
    dueSoonDays: 3,
    overdueRepeatDays: 7,
    tenantsIncluded: true,
    residentBillPayment: true,
    channels: { email: 'SET_UP', push: 'SET_UP' },
  };

  it('shows the section under the billing form to a person who may manage notification settings', async () => {
    const withIt = { ...admin, permissions: [...admin.permissions, 'NOTIFICATION_SETTINGS_MANAGE'] };
    const s = fakeServer({
      'GET /api/v1/me': () => json(withIt),
      'GET /api/v1/billing-settings': () => json(defaults),
      'GET /api/v1/notification-settings': () => json(notifications),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('heading', { name: 'Reminders and notifications' })).toBeInTheDocument();
    expect(screen.getByLabelText(/Bill day of the month/)).toBeInTheDocument();
  });

  it('leaves the section out for a person with billing rights only', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/billing-settings': () => json(defaults) });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    await screen.findByLabelText(/Bill day of the month/);
    expect(screen.queryByRole('heading', { name: 'Reminders and notifications' })).not.toBeInTheDocument();
    expect(s.count('GET /api/v1/notification-settings')).toBe(0);
  });
});
