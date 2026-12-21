import { z } from 'zod';

/** US-6, N9: the code is exactly six ASCII digits (the same rule as the server). Messages are translation keys. */
export const EMAIL_CODE_LENGTH = 6;

export const emailCodeSchema = z.object({
  code: z
    .string()
    .trim()
    .regex(/^[0-9]{6}$/, 'emailConfirm.codeInvalid'),
});

export type EmailCodeInput = z.infer<typeof emailCodeSchema>;
