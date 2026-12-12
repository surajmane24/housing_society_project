export interface MenuItem {
  /** Translation key of the label. */
  labelKey: string;
  /** Route, the same on web and mobile. */
  path: string;
  /** The permission needed to see the item and open the page. No permission: every logged-in person. */
  permission?: string;
}

/**
 * The menu of both apps, one list (design 6.2). A feature adds its entry here with the permission that goes with it
 * (the names are the `Permission` values of the backend, `RolePermissions`).
 */
export const MENU: readonly MenuItem[] = [
  { labelKey: 'menu.home', path: '/' },
  { labelKey: 'menu.people', path: '/people', permission: 'PEOPLE_VIEW' },
  { labelKey: 'menu.profile', path: '/profile' },
];

export function hasPermission(permissions: readonly string[], permission: string | undefined): boolean {
  return permission === undefined || permissions.includes(permission);
}

/** Only what this person may use (AC-3.2). The server decides again on every request. */
export function visibleMenu(permissions: readonly string[], menu: readonly MenuItem[] = MENU): MenuItem[] {
  return menu.filter((item) => hasPermission(permissions, item.permission));
}
