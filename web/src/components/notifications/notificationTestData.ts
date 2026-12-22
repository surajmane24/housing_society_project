import { ME } from '@/test/renderApp';

export const resident = {
  ...ME,
  roles: ['OWNER'],
  permissions: ['PROFILE_OWN', 'NOTIFICATIONS_OWN'],
  flatLabels: ['A-101'],
};

export function inboxItem(over: Record<string, unknown> = {}) {
  return {
    id: 'n1',
    type: 'BILL_ISSUED',
    category: 'BILLS_PAYMENTS',
    title: 'New bill for A-101',
    bodyStart: 'New bill for A-101, Dec 2026: ₹3,837.50, due 10-Jan-2027',
    createdAt: '2026-12-01T01:00:00Z',
    read: false,
    flatLabel: 'A-101',
    ...over,
  };
}

export const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });
