export interface MenuItem {
  /** Translation key of the label. */
  labelKey: string;
  /** Route, the same on web and mobile. */
  path: string;
  /** The permission needed to see the item and open the page; a list: one of them is enough. None: every logged-in person. */
  permission?: string | readonly string[];
  /** Only the web app shows it: import and export of spreadsheets are not on the phone (F-003 Q10). */
  webOnly?: boolean;
  /** Only shown to a person who has at least one current flat (`me.flatLabels`), e.g. "My flat" (F-003 AC-9.5). */
  requiresFlat?: boolean;
}

/** What the menu depends on besides the permissions. */
export interface MenuOptions {
  platform?: 'web' | 'mobile';
  hasFlat?: boolean;
}

/**
 * The menu of both apps, one list (design 6.2). A feature adds its entry here with the permission that goes with it
 * (the names are the `Permission` values of the backend, `RolePermissions`).
 */
export const MENU: readonly MenuItem[] = [
  { labelKey: 'menu.home', path: '/' },
  { labelKey: 'menu.dashboard', path: '/dashboard', permission: ['DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE'] },
  { labelKey: 'menu.notices', path: '/notices', permission: 'NOTICES_VIEW' },
  // not `requiresFlat`: a person whom the committee has not linked yet reads there what to wait for (F-009 AC-2.8)
  { labelKey: 'menu.myComplaints', path: '/my-complaints', permission: 'COMPLAINTS_OWN' },
  { labelKey: 'menu.allComplaints', path: '/complaints', permission: 'COMPLAINTS_MANAGE' },
  { labelKey: 'menu.people', path: '/people', permission: 'PEOPLE_VIEW' },
  { labelKey: 'menu.flats', path: '/flats', permission: 'FLATS_VIEW' },
  { labelKey: 'menu.wings', path: '/wings', permission: 'FLATS_VIEW' },
  { labelKey: 'menu.billing', path: '/bills', permission: 'BILLS_VIEW' },
  // beside billing with its payments (F-012.1); the web shows the number of open lines with it
  { labelKey: 'menu.bankStatements', path: '/bank-statements', permission: 'PAYMENTS_MANAGE', webOnly: true },
  { labelKey: 'menu.expenses', path: '/expenses', permission: 'EXPENSES_VIEW' },
  { labelKey: 'menu.reports', path: '/reports', permission: ['DUES_VIEW', 'COMPLAINTS_MANAGE'], webOnly: true },
  { labelKey: 'menu.importFlats', path: '/flats/import', permission: 'FLATS_IMPORT', webOnly: true },
  { labelKey: 'menu.linkResidents', path: '/flats/link-residents', permission: 'RESIDENTS_MANAGE' },
  { labelKey: 'menu.myFlat', path: '/my-flat', permission: 'MY_FLAT', requiresFlat: true },
  { labelKey: 'menu.myBills', path: '/my-bills', permission: 'MY_BILLS', requiresFlat: true },
  { labelKey: 'menu.myDues', path: '/my-dues', permission: 'MY_DUES', requiresFlat: true },
  { labelKey: 'menu.notifications', path: '/notifications', permission: 'NOTIFICATIONS_OWN' },
  { labelKey: 'menu.notificationLog', path: '/notification-log', permission: 'NOTIFICATION_LOG_VIEW', webOnly: true },
  { labelKey: 'menu.society', path: '/society', permission: 'SOCIETY_VIEW' },
  { labelKey: 'menu.profile', path: '/profile' },
];

/** Whether a person has the permission, or one of several. */
export function hasPermission(
  permissions: readonly string[],
  permission: string | readonly string[] | undefined,
): boolean {
  return permission === undefined || [permission].flat().some((p) => permissions.includes(p));
}

/**
 * Only what this person may use (AC-3.2). The server decides again on every request. `platform` hides `webOnly` items on the
 * phone; `hasFlat` is whether the person has a current flat (`requiresFlat` items need it).
 */
export function visibleMenu(
  permissions: readonly string[],
  options: MenuOptions = {},
  menu: readonly MenuItem[] = MENU,
): MenuItem[] {
  return menu.filter(
    (item) =>
      hasPermission(permissions, item.permission) &&
      !(item.webOnly && options.platform === 'mobile') &&
      !(item.requiresFlat && !options.hasFlat),
  );
}
