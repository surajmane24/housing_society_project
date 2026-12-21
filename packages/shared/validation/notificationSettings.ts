import { z } from './zod';

/** The same ranges as the backend (F-010 AC-11.1, V18 checks). */
export const DUE_SOON_DAYS = { min: 1, max: 15 } as const;
export const OVERDUE_REPEAT_DAYS = { min: 3, max: 30 } as const;

function days(range: { min: number; max: number }) {
  return z
    .string()
    .trim()
    .regex(/^\d{1,2}$/, { error: 'validation.max' })
    .refine((v) => Number(v) >= range.min && Number(v) <= range.max, { error: 'validation.max' });
}

/** The society notification settings form (S-38). Whole numbers only. */
export const societyNotificationSettingsSchema = z.object({
  autoDuesReminders: z.boolean(),
  dueSoonDays: days(DUE_SOON_DAYS),
  overdueRepeatDays: days(OVERDUE_REPEAT_DAYS),
  tenantsIncluded: z.boolean(),
  residentBillPayment: z.boolean(),
});
export type SocietyNotificationSettingsFormInput = z.input<typeof societyNotificationSettingsSchema>;
