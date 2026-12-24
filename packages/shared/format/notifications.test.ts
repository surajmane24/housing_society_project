import { describe, expect, it } from 'vitest';
import { formatInboxTime, formatUnreadCount, notificationTarget } from './notifications';

describe('inbox formatting (F-010 AC-4.1, AC-4.2, AC-4.6)', () => {
  it('shows the time for an item of today in India and the date otherwise', () => {
    const now = new Date('2026-12-16T18:00:00Z'); // 23:30 IST on 16-Dec
    expect(formatInboxTime('2026-12-16T07:00:00Z', now)).toBe('12:30 PM');
    expect(formatInboxTime('2026-12-15T18:29:00Z', now)).toBe('15-Dec-2026'); // 23:59 IST the day before
    expect(formatInboxTime('2026-12-15T18:31:00Z', now)).toBe('12:01 AM'); // 00:01 IST the same day
    expect(() => formatInboxTime('yesterday', now)).toThrow(RangeError);
  });

  it('shows nothing for no unread item, the number up to 99, then 99+', () => {
    expect(formatUnreadCount(0)).toBe('');
    expect(formatUnreadCount(undefined)).toBe('');
    expect(formatUnreadCount(1)).toBe('1');
    expect(formatUnreadCount(99)).toBe('99');
    expect(formatUnreadCount(100)).toBe('99+');
  });

  it('leads "Open" to the page of the Source only while it is available', () => {
    expect(notificationTarget({ kind: 'BILL', id: 'b1', available: true })).toBe('/my-bills/b1');
    expect(notificationTarget({ kind: 'PAYMENT', id: 'p1', available: true })).toBe('/my-payments/p1');
    expect(notificationTarget({ kind: 'FLAT_DUES', id: 'f1', available: true })).toBe('/my-dues');
    expect(notificationTarget({ kind: 'EXPENSE', id: 'e1', available: true })).toBe('/expenses/e1');
    expect(notificationTarget({ kind: 'EXPENSE', id: 'e1', available: false })).toBeNull();
    expect(notificationTarget({ kind: 'NOTICE', id: 'n1', available: true })).toBe('/notices/n1');
    expect(notificationTarget({ kind: 'NOTICE', id: 'n1', available: false })).toBeNull();
    expect(notificationTarget({ kind: 'BILL', id: 'b1', available: false })).toBeNull();
    expect(notificationTarget({ kind: 'SOMETHING_NEW', id: 'x', available: true })).toBeNull();
    expect(notificationTarget(undefined)).toBeNull();
  });
});
