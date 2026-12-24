import { describe, expect, it } from 'vitest';
import spec from '../api/openapi.json';
import { NOTICE_CATEGORIES, NOTICE_STATES, NOTIFICATION_CATEGORIES, NOTIFICATION_TYPES } from '../constants';
import en from './locales/en.json';
import hi from './locales/hi.json';
import mr from './locales/mr.json';

/** Every Delivery reason enum of the contract (the lists that carry PERSON_NOT_ACTIVE). */
function reasonEnums(node: unknown, out: string[][] = []): string[][] {
  if (Array.isArray(node)) {
    node.forEach((n) => reasonEnums(n, out));
  } else if (node && typeof node === 'object') {
    const e = (node as { enum?: unknown }).enum;
    if (Array.isArray(e) && e.includes('PERSON_NOT_ACTIVE')) out.push(e as string[]);
    Object.values(node).forEach((v) => reasonEnums(v, out));
  }
  return out;
}

describe('Delivery reasons (design 3.5; F-010 SEC-7 NO_LONGER_LINKED)', () => {
  const lists = reasonEnums(spec);

  it('the contract lists the same reasons everywhere, including NO_LONGER_LINKED', () => {
    expect(lists.length).toBeGreaterThan(0);
    for (const l of lists) expect([...l].sort()).toEqual([...lists[0]!].sort());
    expect(lists[0]).toContain('NO_LONGER_LINKED');
  });

  it.each([
    ['en', en],
    ['hi', hi],
    ['mr', mr],
  ])('every reason has a %s label', (_lang, texts) => {
    const labels = (texts as { deliveryReason: Record<string, string> }).deliveryReason;
    for (const code of lists[0]!) {
      expect(labels[code], code).toBeTruthy();
    }
  });

  it.each([
    ['en', en],
    ['hi', hi],
    ['mr', mr],
  ])('every Notification type has a %s label (F-007 AC-8.7)', (_lang, texts) => {
    for (const type of NOTIFICATION_TYPES) expect(texts.notificationType[type], type).toBeTruthy();
  });

  it.each([
    ['en', en],
    ['hi', hi],
    ['mr', mr],
  ])(
    'every notification Category, notice category and notice state has a %s label (F-008 AC-12.3, 13.7)',
    (_lang, texts) => {
      for (const c of NOTIFICATION_CATEGORIES) expect(texts.notificationCategory[c], c).toBeTruthy();
      for (const c of NOTICE_CATEGORIES) expect(texts.noticeCategory[c], c).toBeTruthy();
      for (const s of NOTICE_STATES) expect(texts.noticeState[s], s).toBeTruthy();
    },
  );
});
