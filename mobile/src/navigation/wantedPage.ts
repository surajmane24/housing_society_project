import { safeReturnPath } from '@hsp/shared/auth';

/**
 * The page a person wanted when the session ended, or that was asked for at the start without a session (AC-2.3,
 * F-002/BUG-2). It lives in memory only, never in storage. After login, and after the welcome step if there is one, the app
 * opens it. A normal logout forgets it. Reuses `safeReturnPath` of the web: the same rules for what counts as a page.
 */
let wanted: string | null = null;

export const wantedPage = {
  /** Remembers a page. "/" and the login screens are not worth remembering. */
  remember(path: string | null | undefined): void {
    const safe = safeReturnPath(path);
    wanted = safe === '/' ? null : safe;
  },
  /** Returns the page once and forgets it; null when nothing was wanted. */
  take(): string | null {
    const page = wanted;
    wanted = null;
    return page;
  },
  forget(): void {
    wanted = null;
  },
  peek: (): string | null => wanted,
};
