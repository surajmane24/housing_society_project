import { ME } from '@/test/renderApp';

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

/** A picture as the browser gives it; only its first bytes are read here. */
export const photoFile = (name = 'kitchen.jpg') =>
  new File([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4, 5])], name, { type: 'image/jpeg' });
export const pdfFile = (name = 'bill.pdf') => new File(['%PDF-1.7\n%%EOF'], name, { type: 'application/pdf' });
