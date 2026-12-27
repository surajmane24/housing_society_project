import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { buildInviteText } from './inviteText';

describe('buildInviteText (AC-5.5)', () => {
  it('names the society and the address, and holds no code or link secret', () => {
    const i18n = createI18n('en');
    const text = buildInviteText(i18n.t.bind(i18n), {
      societyName: 'Green Park Society',
      webAppUrl: 'https://app.example.in',
    });
    expect(text).toBe(
      'You are invited to Green Park Society on HSP. Open https://app.example.in and log in with this mobile number; the code comes to the e-mail address you gave the committee.',
    );
    expect(text).not.toMatch(/[0-9]{6}/);
    expect(text).not.toMatch(/[?&=]/);
    expect(text).not.toContain('@'); // F-025 AC-6.9: no address either
  });
});
