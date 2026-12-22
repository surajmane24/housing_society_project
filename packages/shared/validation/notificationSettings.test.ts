import { describe, expect, it } from 'vitest';
import { societyNotificationSettingsSchema } from './notificationSettings';

const ok = {
  autoDuesReminders: false,
  dueSoonDays: '3',
  overdueRepeatDays: '7',
  tenantsIncluded: true,
  residentBillPayment: true,
};

describe('society notification settings schema (AC-11.1)', () => {
  it('takes the edges of both ranges', () => {
    for (const [a, b] of [
      ['1', '3'],
      ['15', '30'],
    ]) {
      expect(societyNotificationSettingsSchema.safeParse({ ...ok, dueSoonDays: a, overdueRepeatDays: b }).success).toBe(
        true,
      );
    }
  });

  it('refuses outside the ranges, fractions, exponents, signs and empty values', () => {
    for (const bad of ['0', '16', '', ' ', '1e1', '-1', '3.5', '+3', 'abc', '123']) {
      expect(societyNotificationSettingsSchema.safeParse({ ...ok, dueSoonDays: bad }).success, `due ${bad}`).toBe(
        false,
      );
    }
    for (const bad of ['2', '31', '', '1e1', '-7', '7.0']) {
      expect(
        societyNotificationSettingsSchema.safeParse({ ...ok, overdueRepeatDays: bad }).success,
        `repeat ${bad}`,
      ).toBe(false);
    }
  });
});
