import { describe, expect, it } from 'vitest';
import { emailCodeSchema } from './emailConfirmation';

describe('emailCodeSchema (AC-6.3)', () => {
  it('accepts exactly six digits, also with spaces around', () => {
    expect(emailCodeSchema.safeParse({ code: '123456' }).success).toBe(true);
    expect(emailCodeSchema.safeParse({ code: ' 000012 ' }).success).toBe(true);
  });

  it.each(['', '12345', '1234567', '12a456', '1e5123', '-12345', '12 456', '١٢٣٤٥٦', '123456\n7', '<b>12</b>'])(
    'refuses %j',
    (code) => {
      const result = emailCodeSchema.safeParse({ code });
      expect(result.success).toBe(false);
      if (!result.success) expect(result.error.issues[0]?.message).toBe('emailConfirm.codeInvalid');
    },
  );
});
