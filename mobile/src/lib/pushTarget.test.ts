import { notificationTarget } from '@hsp/shared/format';
import type * as Notifications from 'expo-notifications';
import { pushTarget } from '@/lib/push';

jest.mock('expo-secure-store', () => ({}));
jest.mock('expo-notifications', () => ({}));

const ITEM = '0f8fad5b-d9cb-469f-a165-70867728950e';
const COMPLAINT = '0f8fad5b-d9cb-469f-a165-7086772895aa';
const push = (data: object) =>
  ({ notification: { request: { content: { data } } } }) as unknown as Notifications.NotificationResponse;

describe('from a push about a complaint to the complaint (F-009 AC-4.8, design 6.4)', () => {
  it('the push leads to the Inbox item, and the item to the complaint', () => {
    expect(pushTarget(push({ inboxItemId: ITEM }))).toBe(`/notifications/${ITEM}?open=1`);
    expect(notificationTarget({ kind: 'COMPLAINT', id: COMPLAINT, available: true })).toBe(`/complaints/${COMPLAINT}`);
  });

  it('a complaint named in the push itself opens nothing: only the server says what an item is about', () => {
    expect(pushTarget(push({ complaintId: COMPLAINT, kind: 'COMPLAINT' }))).toBeNull();
    expect(pushTarget(push({ inboxItemId: `../complaints/${COMPLAINT}` }))).toBeNull();
  });
});
