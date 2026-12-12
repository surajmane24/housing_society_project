import type { Translate } from '../api/errors';

/**
 * The text an admin copies to invite somebody (AC-5.5). It names the society and the address of the app and says "log
 * in with this mobile number". It holds no code and no secret link; the system sends nothing itself (Q6).
 */
export function buildInviteText(t: Translate, input: { societyName: string; webAppUrl: string }): string {
  return t('invite.text', { society: input.societyName, url: input.webAppUrl });
}
