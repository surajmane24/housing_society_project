import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { cancelTypedSchema } from './billing';
import { complaintReasonSchema } from './complaints';
import { reverseReasonSchema } from './payments';
import { reasonSchema } from './reason';

interface Case {
  value: string;
  repeat?: number;
  key: string | null;
  stored?: string;
  note: string;
}
// The same file as the Java test ReasonRulesTest: the forms refuse exactly what the server refuses, and send what it stores
const { cases } = JSON.parse(readFileSync(new URL('../test-fixtures/reason-rules.json', import.meta.url), 'utf8')) as {
  cases: Case[];
};

type Answer =
  { success: true; data: { reason: string } } | { success: false; error: { issues: { message: string }[] } };
const forms: [string, (reason: string) => Answer][] = [
  ['reasonSchema', (reason) => reasonSchema.safeParse({ reason })],
  ['reverseReasonSchema', (reason) => reverseReasonSchema.safeParse({ kind: 'PAYMENT_FAILED', reason })],
  ['cancelTypedSchema', (reason) => cancelTypedSchema('3', 'wrong').safeParse({ reason, typed: '3' })],
  ['reopen a complaint', (reason) => complaintReasonSchema('reopenReason').safeParse({ reason })],
  ['take away', (reason) => complaintReasonSchema('removalReason').safeParse({ reason })],
];

describe.each(forms)('the one rule for a reason (B-055, B-057): %s', (_name, check) => {
  it.each(cases)('$note', ({ value, repeat = 1, key, stored }) => {
    const typed = value.repeat(repeat);
    const result = check(typed);
    if (result.success) {
      expect(key).toBeNull();
      expect(result.data.reason).toBe(stored ?? typed);
    } else {
      expect(result.error.issues.map((i) => i.message)).toEqual([key]);
    }
  });
});

describe('the other reasons of a complaint are cleaned in the same way', () => {
  it('not solved: 5 to 500, withdraw: up to 200 or nothing', () => {
    const notSolved = complaintReasonSchema('notSolvedReason');
    const withdraw = complaintReasonSchema('withdrawReason');
    expect(notSolved.safeParse({ reason: 'x\u200b\u200b\u200b\u200b' }).success).toBe(false);
    expect(notSolved.parse({ reason: '\u200bअजून गळते आहे\u00a0' }).reason).toBe('अजून गळते आहे');
    expect(withdraw.parse({ reason: '\u200b\u00a0' }).reason).toBe('');
  });
});
