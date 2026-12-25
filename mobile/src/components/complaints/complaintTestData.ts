import { ME } from '@/test/server';

export * from '../../../../packages/shared/test-fixtures/complaints';

export const resident = {
  ...ME,
  name: 'Ravi',
  roles: ['OWNER'],
  flatLabels: ['A-302'],
  permissions: ['PROFILE_OWN', 'MY_FLAT', 'COMPLAINTS_OWN'],
};
export const handler = {
  ...ME,
  roles: ['COMMITTEE_MEMBER'],
  permissions: ['PROFILE_OWN', 'PEOPLE_VIEW', 'COMPLAINTS_MANAGE'],
};
/** A committee member who lives here and may raise complaints too. */
export const both = { ...handler, permissions: [...handler.permissions, 'MY_FLAT', 'COMPLAINTS_OWN'] };
