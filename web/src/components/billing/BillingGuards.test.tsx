import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { BillingSettingsScreen } from './BillingSettingsScreen';
import { BillingTabs } from './BillingTabs';
import { ChargeHeadsScreen } from './ChargeHeadsScreen';
import { OneTimeChargeFormScreen } from './OneTimeChargeFormScreen';
import { OneTimeChargeScreen } from './OneTimeChargeScreen';
import { OneTimeChargesScreen } from './OneTimeChargesScreen';

const committee = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };

describe('billing set-up pages need BILLING_MANAGE (AC-4.7)', () => {
  it.each([
    ['settings', <BillingSettingsScreen key="s" />],
    ['charge heads', <ChargeHeadsScreen key="h" />],
  ])(
    'a committee member sees "You do not have access" on %s and no set-up call is made',
    async (_name, screenElement) => {
      const s = fakeServer({ 'GET /api/v1/me': () => json(committee) });
      renderApp(<RequirePermission permission="BILLING_MANAGE">{screenElement}</RequirePermission>, { fetch: s.fetch });
      expect(await screen.findByTestId('forbidden')).toBeInTheDocument();
      expect(s.count('GET /api/v1/billing-settings')).toBe(0);
      expect(s.count('GET /api/v1/charge-heads')).toBe(0);
    },
  );
});

describe('one-time charges: page guards and the Billing menu (F-006 AC-8.3)', () => {
  const as = (permissions: string[]) =>
    fakeServer({ 'GET /api/v1/me': () => json({ ...ME, permissions: ['PROFILE_OWN', ...permissions] }) });

  it.each([
    ['the list', 'BILLS_VIEW', <OneTimeChargesScreen key="l" />, ['MY_BILLS', 'MY_DUES']],
    ['the details', 'BILLS_VIEW', <OneTimeChargeScreen key="d" id="c1" />, ['MY_BILLS', 'MY_DUES']],
    ['the form', 'BILLING_MANAGE', <OneTimeChargeFormScreen key="f" />, ['BILLS_VIEW']],
  ])('%s needs %s: "You do not have access" and no call', async (_name, permission, element, has) => {
    const s = as(has);
    renderApp(<RequirePermission permission={permission}>{element}</RequirePermission>, { fetch: s.fetch });
    expect(await screen.findByTestId('forbidden')).toBeInTheDocument();
    expect(s.calls.filter((c) => c.key.includes('one-time-charges'))).toEqual([]);
  });

  it('the tab "One-time charges" is there with BILLS_VIEW and not without it', async () => {
    const first = renderApp(<BillingTabs />, { fetch: as(['BILLS_VIEW']).fetch });
    expect(await screen.findByRole('link', { name: 'One-time charges' })).toHaveAttribute('href', '/billing/charges');
    first.unmount();
    const s = as(['DUES_VIEW']);
    renderApp(<BillingTabs />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Dues' });
    expect(screen.queryByRole('link', { name: 'One-time charges' })).not.toBeInTheDocument();
  });
});
