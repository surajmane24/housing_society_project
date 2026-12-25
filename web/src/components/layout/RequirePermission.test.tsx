import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { AppShell } from './AppShell';
import { RequirePermission } from './RequirePermission';

const resident = { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'SESSION_OWN'] };

describe('permissions in the screens (AC-3.2)', () => {
  it('a page for PEOPLE_VIEW shows "You do not have access" to a resident', async () => {
    const server = fakeServer({ 'GET /api/v1/me': () => json(resident) });
    renderApp(<RequirePermission permission="PEOPLE_VIEW">people list</RequirePermission>, { fetch: server.fetch });
    expect(await screen.findByText('You do not have access')).toBeInTheDocument();
    expect(screen.queryByText('people list')).not.toBeInTheDocument();
  });

  it('the same page is shown to somebody with the permission', async () => {
    const server = fakeServer({ 'GET /api/v1/me': () => json(ME) });
    renderApp(<RequirePermission permission="PEOPLE_VIEW">people list</RequirePermission>, { fetch: server.fetch });
    expect(await screen.findByText('people list')).toBeInTheDocument();
  });

  it('a page for several kinds of people needs one of its permissions (F-009)', async () => {
    const either = <RequirePermission permission={['COMPLAINTS_OWN', 'PEOPLE_VIEW']}>one complaint</RequirePermission>;
    const { unmount } = renderApp(either, { fetch: fakeServer({ 'GET /api/v1/me': () => json(ME) }).fetch });
    expect(await screen.findByText('one complaint')).toBeInTheDocument();
    unmount();
    renderApp(either, { fetch: fakeServer({ 'GET /api/v1/me': () => json(resident) }).fetch });
    expect(await screen.findByText('You do not have access')).toBeInTheDocument();
    expect(screen.queryByText('one complaint')).not.toBeInTheDocument();
  });

  it('the menu of a resident has no People; the menu of an admin has', async () => {
    const asResident = renderApp(<AppShell>x</AppShell>, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json(resident) }).fetch,
    });
    expect(await screen.findByText('Green Meadows Society')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'People' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My profile' })).toBeInTheDocument();
    asResident.unmount();

    renderApp(<AppShell>x</AppShell>, { fetch: fakeServer({ 'GET /api/v1/me': () => json(ME) }).fetch });
    expect(await screen.findByRole('link', { name: 'People' })).toBeInTheDocument();
  });
});
