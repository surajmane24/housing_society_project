import { describe, expect, it } from 'vitest';
import { hasPermission, MENU, visibleMenu, type MenuItem } from './menu';

describe('menu (AC-3.2)', () => {
  it('a resident sees home, the society profile and the profile, not people or flats', () => {
    const paths = visibleMenu(['PROFILE_OWN', 'SESSION_OWN', 'SOCIETY_VIEW']).map((i) => i.path);
    expect(paths).toEqual(['/', '/society', '/profile']);
  });

  it('a person with PEOPLE_VIEW also sees people', () => {
    expect(visibleMenu(['PEOPLE_VIEW']).map((i) => i.path)).toContain('/people');
  });

  it('a committee member sees flats and wings; the society profile needs SOCIETY_VIEW', () => {
    const paths = visibleMenu(['PEOPLE_VIEW', 'FLATS_VIEW', 'SOCIETY_VIEW']).map((i) => i.path);
    expect(paths).toEqual(['/', '/people', '/flats', '/wings', '/society', '/profile']);
  });

  it('link residents needs RESIDENTS_MANAGE and my flat needs a flat of the person (F-003 AC-9.5, AC-10.1)', () => {
    expect(visibleMenu(['RESIDENTS_MANAGE']).map((i) => i.path)).toContain('/flats/link-residents');
    expect(visibleMenu(['FLATS_VIEW']).map((i) => i.path)).not.toContain('/flats/link-residents');
    expect(visibleMenu(['MY_FLAT'], { hasFlat: true }).map((i) => i.path)).toContain('/my-flat');
    expect(visibleMenu(['MY_FLAT'], { hasFlat: false }).map((i) => i.path)).not.toContain('/my-flat');
    expect(
      visibleMenu(['MY_FLAT', 'RESIDENTS_MANAGE'], { hasFlat: true, platform: 'mobile' }).map((i) => i.path),
    ).toEqual(['/', '/flats/link-residents', '/my-flat', '/profile']);
  });

  it('hasPermission: no permission needed means yes', () => {
    expect(hasPermission([], undefined)).toBe(true);
    expect(hasPermission([], 'PEOPLE_VIEW')).toBe(false);
  });

  it('every item has a path that starts with a slash and a label key under menu.', () => {
    for (const item of MENU) {
      expect(item.path.startsWith('/')).toBe(true);
      expect(item.labelKey.startsWith('menu.')).toBe(true);
    }
  });
});

describe('billing entries (F-004 AC-4.7, AC-13.5)', () => {
  it('Billing needs BILLS_VIEW and shows on the phone too', () => {
    expect(visibleMenu(['BILLS_VIEW'], { platform: 'web' }).map((i) => i.path)).toContain('/bills');
    expect(visibleMenu(['BILLS_VIEW'], { platform: 'mobile' }).map((i) => i.path)).toContain('/bills');
    expect(visibleMenu(['FLATS_VIEW', 'PEOPLE_VIEW']).map((i) => i.path)).not.toContain('/bills');
  });
  it('My dues and payments needs MY_DUES and a flat of the person (F-005)', () => {
    expect(visibleMenu(['MY_DUES'], { hasFlat: true }).map((i) => i.path)).toContain('/my-dues');
    expect(visibleMenu(['MY_DUES'], { hasFlat: false }).map((i) => i.path)).not.toContain('/my-dues');
    expect(visibleMenu(['MY_BILLS'], { hasFlat: true }).map((i) => i.path)).not.toContain('/my-dues');
  });

  it('My bills needs MY_BILLS and a flat of the person', () => {
    expect(visibleMenu(['MY_BILLS'], { hasFlat: true }).map((i) => i.path)).toContain('/my-bills');
    expect(visibleMenu(['MY_BILLS'], { hasFlat: false }).map((i) => i.path)).not.toContain('/my-bills');
    expect(visibleMenu(['SOCIETY_VIEW', 'HOUSEHOLD_FAMILY'], { hasFlat: true }).map((i) => i.path)).not.toContain(
      '/my-bills',
    );
  });
});

describe('bank statements (F-012.1)', () => {
  it('needs PAYMENTS_MANAGE, stands beside billing, and is never on the phone', () => {
    const paths = visibleMenu(['BILLS_VIEW', 'PAYMENTS_MANAGE'], { platform: 'web' }).map((i) => i.path);
    expect(paths.slice(paths.indexOf('/bills'), paths.indexOf('/bills') + 2)).toEqual(['/bills', '/bank-statements']);
    expect(visibleMenu(['PAYMENTS_MANAGE'], { platform: 'mobile' }).map((i) => i.path)).not.toContain(
      '/bank-statements',
    );
    expect(visibleMenu(['BILLS_VIEW', 'DUES_VIEW', 'BILLING_MANAGE']).map((i) => i.path)).not.toContain(
      '/bank-statements',
    );
  });
});

describe('menu options: webOnly and requiresFlat (F-003 AC-11.12, AC-9.5)', () => {
  const menu: MenuItem[] = [
    { labelKey: 'menu.home', path: '/' },
    { labelKey: 'menu.myFlat', path: '/my-flat', permission: 'MY_FLAT', requiresFlat: true },
    { labelKey: 'menu.import', path: '/flats/import', permission: 'FLATS_IMPORT', webOnly: true },
  ];
  const both = ['MY_FLAT', 'FLATS_IMPORT'];

  it('an item for the web only is never shown on the phone, whatever the permissions', () => {
    expect(visibleMenu(both, { platform: 'mobile', hasFlat: true }, menu).map((i) => i.path)).toEqual([
      '/',
      '/my-flat',
    ]);
    expect(visibleMenu(both, { platform: 'web', hasFlat: true }, menu).map((i) => i.path)).toEqual([
      '/',
      '/my-flat',
      '/flats/import',
    ]);
    expect(visibleMenu(both, {}, menu).map((i) => i.path)).toContain('/flats/import');
  });

  it('"My flat" needs a current flat as well as the permission', () => {
    expect(visibleMenu(both, { platform: 'web', hasFlat: false }, menu).map((i) => i.path)).toEqual([
      '/',
      '/flats/import',
    ]);
    expect(visibleMenu([], { hasFlat: true }, menu).map((i) => i.path)).toEqual(['/']);
  });
});

describe('notification log entry (F-010 AC-13.3)', () => {
  it('needs NOTIFICATION_LOG_VIEW and is only on the web', () => {
    expect(visibleMenu(['NOTIFICATION_LOG_VIEW'], { platform: 'web' }).map((i) => i.path)).toContain(
      '/notification-log',
    );
    expect(visibleMenu(['NOTIFICATION_LOG_VIEW'], { platform: 'mobile' }).map((i) => i.path)).not.toContain(
      '/notification-log',
    );
    expect(visibleMenu(['NOTIFICATIONS_OWN', 'PEOPLE_VIEW', 'FLATS_VIEW']).map((i) => i.path)).not.toContain(
      '/notification-log',
    );
  });
});

describe('expenses entry (F-007 AC-9.5)', () => {
  it('needs EXPENSES_VIEW, stands after Billing and shows on the web and the phone', () => {
    const paths = visibleMenu(['BILLS_VIEW', 'EXPENSES_VIEW'], { platform: 'web' }).map((i) => i.path);
    expect(paths.indexOf('/expenses')).toBe(paths.indexOf('/bills') + 1);
    expect(visibleMenu(['EXPENSES_VIEW'], { platform: 'mobile' }).map((i) => i.path)).toContain('/expenses');
    expect(
      visibleMenu(['BILLS_VIEW', 'FLATS_VIEW', 'PEOPLE_VIEW', 'MY_DUES', 'MY_BILLS'], { hasFlat: true }).map(
        (i) => i.path,
      ),
    ).not.toContain('/expenses');
  });
});

describe('notices entry (F-008 AC-8.1)', () => {
  it('needs NOTICES_VIEW, stands after Home and shows on the web and the phone, also without a flat', () => {
    for (const platform of ['web', 'mobile'] as const)
      expect(visibleMenu(['PEOPLE_VIEW', 'NOTICES_VIEW'], { platform, hasFlat: false }).map((i) => i.path)).toEqual([
        '/',
        '/notices',
        '/people',
        '/profile',
      ]);
    expect(visibleMenu(['PEOPLE_VIEW', 'NOTICES_MANAGE']).map((i) => i.path)).not.toContain('/notices');
  });
});

describe('complaints entries (F-009 AC-6.8, AC-16.2)', () => {
  // what `RolePermissions` of the backend gives each role; a person with several roles has all of them
  const permissions = {
    SOCIETY_ADMIN: ['PEOPLE_VIEW', 'NOTICES_VIEW', 'COMPLAINTS_MANAGE'],
    COMMITTEE_MEMBER: ['PEOPLE_VIEW', 'NOTICES_VIEW', 'COMPLAINTS_MANAGE'],
    TREASURER: ['PEOPLE_VIEW', 'NOTICES_VIEW'],
    OWNER: ['MY_FLAT', 'NOTICES_VIEW', 'COMPLAINTS_OWN'],
    TENANT: ['MY_FLAT', 'NOTICES_VIEW', 'COMPLAINTS_OWN'],
    FAMILY_MEMBER: ['MY_FLAT', 'NOTICES_VIEW', 'COMPLAINTS_OWN'],
  } as const;
  const shown = (...roles: (keyof typeof permissions)[]) =>
    visibleMenu(
      roles.flatMap((r) => [...permissions[r]]),
      { hasFlat: true },
    )
      .map((i) => i.path)
      .filter((path) => path.includes('complaints'));

  it.each([
    ['SOCIETY_ADMIN', ['/complaints']],
    ['COMMITTEE_MEMBER', ['/complaints']],
    ['TREASURER', []],
    ['OWNER', ['/my-complaints']],
    ['TENANT', ['/my-complaints']],
    ['FAMILY_MEMBER', ['/my-complaints']],
  ] as const)('%s sees %j', (role, paths) => expect(shown(role)).toEqual(paths));

  it('a committee member who lives here sees both', () => {
    expect(shown('OWNER', 'COMMITTEE_MEMBER')).toEqual(['/my-complaints', '/complaints']);
  });

  it('a person who is not linked yet has the entry too: the page says what to wait for (AC-2.8)', () => {
    expect(visibleMenu(['COMPLAINTS_OWN'], { hasFlat: false }).map((i) => i.path)).toContain('/my-complaints');
  });

  it('no permission, no entry', () => {
    expect(visibleMenu(['PEOPLE_VIEW', 'NOTICES_VIEW', 'MY_FLAT'], { hasFlat: true }).map((i) => i.path)).not.toEqual(
      expect.arrayContaining([expect.stringContaining('complaints')]),
    );
  });
});

describe('dashboard and reports entries (F-012 AC-3.5, 13.3)', () => {
  // the permissions of `RolePermissions` (backend) that matter here
  const permissions = {
    SOCIETY_ADMIN: ['BILLS_VIEW', 'DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE'],
    TREASURER: ['BILLS_VIEW', 'DUES_VIEW', 'EXPENSES_VIEW'],
    COMMITTEE_MEMBER: ['PEOPLE_VIEW', 'FLATS_VIEW', 'COMPLAINTS_MANAGE'],
    OWNER: ['MY_FLAT', 'MY_BILLS', 'MY_DUES', 'COMPLAINTS_OWN'],
    TENANT: ['MY_FLAT', 'MY_BILLS', 'MY_DUES', 'COMPLAINTS_OWN'],
    FAMILY_MEMBER: ['MY_FLAT', 'COMPLAINTS_OWN'],
  } as const;
  type RoleName = keyof typeof permissions;
  const shown = (roles: readonly RoleName[], platform: 'web' | 'mobile') =>
    visibleMenu(
      roles.flatMap((r) => [...permissions[r]]),
      { platform, hasFlat: true },
    )
      .map((i) => i.path)
      .filter((path) => path === '/dashboard' || path === '/reports');

  it.each([
    [['SOCIETY_ADMIN'], ['/dashboard', '/reports']],
    [['TREASURER'], ['/dashboard', '/reports']],
    [['COMMITTEE_MEMBER'], ['/dashboard', '/reports']],
    [
      ['TREASURER', 'COMMITTEE_MEMBER'],
      ['/dashboard', '/reports'],
    ],
    [
      ['OWNER', 'COMMITTEE_MEMBER'],
      ['/dashboard', '/reports'],
    ],
    [['OWNER'], []],
    [['TENANT'], []],
    [['FAMILY_MEMBER'], []],
    [['OWNER', 'FAMILY_MEMBER'], []],
  ] as [RoleName[], string[]][])('%j sees %j on the web', (roles, paths) => expect(shown(roles, 'web')).toEqual(paths));

  it('the phone never shows the reports', () => expect(shown(['SOCIETY_ADMIN'], 'mobile')).not.toContain('/reports'));

  it.each([
    [['SOCIETY_ADMIN'], ['/dashboard']],
    [['TREASURER'], ['/dashboard']],
    [['COMMITTEE_MEMBER'], ['/dashboard']],
    [['TREASURER', 'COMMITTEE_MEMBER'], ['/dashboard']],
    [['OWNER'], []],
    [['TENANT'], []],
    [['FAMILY_MEMBER'], []],
    [['OWNER', 'FAMILY_MEMBER'], []],
  ] as [RoleName[], string[]][])('%j sees %j on the phone, never the reports (AC-12.1, 12.3)', (roles, paths) =>
    expect(shown(roles, 'mobile')).toEqual(paths),
  );

  it('expenses alone open the dashboard, not the reports (AC-5.8)', () => {
    const paths = visibleMenu(['EXPENSES_VIEW']).map((i) => i.path);
    expect(paths).toContain('/dashboard');
    expect(paths).not.toContain('/reports');
  });

  it('Dashboard stands after Home', () => expect(visibleMenu(['DUES_VIEW'])[1]?.path).toBe('/dashboard'));

  it('hasPermission with several: one is enough, an empty list is never enough', () => {
    expect(hasPermission(['B'], ['A', 'B'])).toBe(true);
    expect(hasPermission(['C'], ['A', 'B'])).toBe(false);
    expect(hasPermission(['A'], [])).toBe(false);
  });
});
