import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { admin } from './expenseTestData';
import { ExpenseSettingsScreen } from './ExpenseSettingsScreen';

const URL_ = '/api/v1/expense-settings';
const societyAdmin = { ...admin, permissions: [...admin.permissions, 'EXPENSE_SETTINGS_MANAGE'] };
const NAME = 'Expenses need approval by a second person';

/** A server that keeps the setting. */
const open = (start: object, put?: () => Response, me: object = societyAdmin) => {
  let state: object = start;
  const s = fakeServer({
    'GET /api/v1/me': () => json(me),
    [`GET ${URL_}`]: () => json(state),
    [`PUT ${URL_}`]: async (r) => {
      if (put) return put();
      const body = (await r.clone().json()) as { approvalRequired: boolean; version?: number };
      state = { approvalRequired: body.approvalRequired, version: (body.version ?? -1) + 1, approvers: 2 };
      return json(state);
    },
  });
  renderApp(<ExpenseSettingsScreen />, { fetch: s.fetch });
  return { s, change: (next: object) => (state = next) };
};
const box = () => screen.findByRole('checkbox', { name: NAME });

describe('expense settings (S-49; F-007 US-5)', () => {
  it('is Off when nobody saved it, and a Society Admin turns it on and off again', async () => {
    const { s } = open({ approvalRequired: false, approvers: 2 });
    expect(await box()).not.toBeChecked();
    expect(screen.getByTestId('approvers')).toHaveTextContent('Admins and Treasurers now: 2');
    const save = screen.getByRole('button', { name: 'Save' });
    expect(save).toBeDisabled();
    await userEvent.click(await box());
    await userEvent.click(save);
    expect(await screen.findByText('The setting is saved.')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === `PUT ${URL_}`)?.body).toEqual({ approvalRequired: true });
    await waitFor(async () => expect(await box()).toBeChecked());
    await userEvent.click(await box());
    await userEvent.click(save);
    await waitFor(() => expect(s.count(`PUT ${URL_}`)).toBe(2));
    expect(s.calls.filter((c) => c.key === `PUT ${URL_}`)[1]?.body).toEqual({ approvalRequired: false, version: 0 });
  });

  it('a Treasurer sees it and cannot change it (AC-5.2)', async () => {
    open({ approvalRequired: true, version: 3, approvers: 2 }, undefined, admin);
    expect(await box()).toBeChecked();
    expect(await box()).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument();
    expect(screen.getByText('Only a Society Admin can change this setting.')).toBeInTheDocument();
  });

  it('says that two people are needed (AC-5.3)', async () => {
    open({ approvalRequired: false, approvers: 1 }, () => problem(409, 'APPROVAL_NEEDS_TWO'));
    await userEvent.click(await box());
    expect(screen.getByTestId('approvers')).toHaveTextContent('1 · It can be turned on when there are at least two.');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Approval needs at least two Admins or Treasurers')).toBeInTheDocument();
    expect(await box()).not.toBeChecked();
  });

  it('shows the present value when somebody else was faster', async () => {
    const { change } = open({ approvalRequired: false, version: 1, approvers: 2 }, () => {
      change({ approvalRequired: true, version: 2, approvers: 2 });
      return problem(409, 'CONCURRENT_MODIFICATION');
    });
    await userEvent.click(await box());
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Somebody else changed this setting/)).toBeInTheDocument();
    await waitFor(async () => expect(await box()).toBeChecked());
  });

  it('says when it cannot be loaded', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), [`GET ${URL_}`]: () => problem(404, 'NOT_FOUND') });
    renderApp(<ExpenseSettingsScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The expense settings could not be loaded.')).toBeInTheDocument();
  });
});
