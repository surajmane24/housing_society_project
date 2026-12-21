import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { buildReminderText, reminderBlockedText, reminderChannelText, type ReminderAccount } from './reminderText';

const account = {
  societyName: 'Green Park CHS',
  flatLabel: 'A-302',
  totalDues: '7066.12',
  overdueAmount: '3175.00',
  oldestDueDate: '2027-01-16',
};

describe('buildReminderText (AC-17.1, 17.2)', () => {
  for (const lang of ['en', 'hi', 'mr'] as const) {
    it(`has society, flat, total, overdue and the oldest due date in ${lang}`, () => {
      const text = buildReminderText(createI18n(lang).getFixedT(lang), account);
      expect(text).toContain('Green Park CHS');
      expect(text).toContain('A-302');
      expect(text).toContain('₹7,066.12');
      expect(text).toContain('₹3,175.00');
      expect(text).toContain('16-Jan-2027');
      expect(text.split('\n').length).toBeGreaterThanOrEqual(4);
    });
  }

  it('is different in each language', () => {
    const texts = (['en', 'hi', 'mr'] as const).map((l) => buildReminderText(createI18n(l).getFixedT(l), account));
    expect(new Set(texts).size).toBe(3);
  });

  it('leaves out the overdue line at 0 and without a date', () => {
    const text = buildReminderText(createI18n('en').getFixedT('en'), {
      ...account,
      overdueAmount: '0.00',
      oldestDueDate: undefined,
    });
    expect(text).not.toContain('overdue');
    expect(text).not.toContain('Jan');
  });

  it('has no number, no link and no name of a person', () => {
    for (const lang of ['en', 'hi', 'mr'] as const) {
      const text = buildReminderText(createI18n(lang).getFixedT(lang), account);
      expect(text).not.toMatch(/https?:|www\.|@/);
      expect(text).not.toMatch(/\d{10}/);
    }
  });
});

// F-010 D-4: the same file as DuesReminderTextTest.java, so the text HSP sends and the copy-and-share text are one wording
const fixture = JSON.parse(readFileSync(new URL('../test-fixtures/reminder-text.json', import.meta.url), 'utf8')) as {
  cases: Array<{
    name: string;
    account: ReminderAccount;
    expected: Record<'en' | 'hi' | 'mr', string>;
  }>;
};

describe('buildReminderText reproduces the shared fixture reminder-text.json (F-010 D-4)', () => {
  for (const c of fixture.cases) {
    for (const lang of ['en', 'hi', 'mr'] as const) {
      it(`${c.name} in ${lang}`, () => {
        expect(buildReminderText(createI18n(lang).getFixedT(lang), c.account)).toBe(c.expected[lang]);
      });
    }
  }
});

describe('the words of the reminder sent through HSP (S-40, web and phone)', () => {
  it('names a channel that will send, and the reason of one that will not, in every language', () => {
    for (const lang of ['en', 'hi', 'mr'] as const) {
      const t = createI18n(lang).getFixedT(lang);
      expect(reminderChannelText(t, 'push', { willSend: true })).toBe(t('sendReminder.channel.push'));
      const off = reminderChannelText(t, 'email', { willSend: false, reason: 'NO_CONFIRMED_EMAIL' });
      expect(off).toContain(t('sendReminder.channelOff.NO_CONFIRMED_EMAIL'));
      expect(off).not.toContain('sendReminder.');
    }
  });

  it('says when it can be sent again, and nothing when it can be sent now', () => {
    const t = createI18n('en').getFixedT('en');
    expect(reminderBlockedText(t, { blockedReason: null })).toBeNull();
    expect(
      reminderBlockedText(t, {
        blockedReason: 'REMINDED_RECENTLY',
        lastReminder: { at: '2026-12-21T04:30:00Z' },
        nextAllowedAt: '2026-12-22T04:30:00Z',
      }),
    ).toMatch(/^Last reminder sent 21-Dec-2026.*; you can send again after 22-Dec-2026/);
    expect(reminderBlockedText(t, { blockedReason: 'NOBODY' })).toBe(
      'Nobody in this flat can receive HSP messages. Use Reminder text.',
    );
    for (const lang of ['hi', 'mr'] as const) {
      const l = createI18n(lang).getFixedT(lang);
      for (const r of ['REMINDED_RECENTLY', 'NOBODY', 'NO_DUES']) {
        expect(reminderBlockedText(l, { blockedReason: r })).not.toContain('sendReminder.');
      }
    }
  });
});
