import { describe, expect, it } from 'vitest';
import { notificationTarget } from './notifications';

describe('"Open" of an Inbox item about complaints (F-009 AC-4.8, AC-13.11)', () => {
  it('leads to the complaint, for a resident and a handler the same page', () => {
    expect(notificationTarget({ kind: 'COMPLAINT', id: 'c1', available: true })).toBe('/complaints/c1');
  });

  it('the weekly summary leads to the list of the late ones', () => {
    expect(notificationTarget({ kind: 'COMPLAINT_LIST', id: 's1', available: true })).toBe(
      '/complaints?pastTarget=true',
    );
  });

  it('leads nowhere when the person may not see it any more', () => {
    expect(notificationTarget({ kind: 'COMPLAINT', id: 'c1', available: false })).toBeNull();
    expect(notificationTarget({ kind: 'COMPLAINT_LIST', id: 's1', available: false })).toBeNull();
  });
});
