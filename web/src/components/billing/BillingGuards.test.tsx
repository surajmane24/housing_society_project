import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { BillingSettingsScreen } from './BillingSettingsScreen';
import { ChargeHeadsScreen } from './ChargeHeadsScreen';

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
