import { execFileSync } from 'node:child_process';

const CONTAINER = process.env.E2E_DB_CONTAINER ?? 'hsp-postgres-1';
export const DATABASE = process.env.E2E_DATABASE ?? 'hsp_f002_web';

/**
 * Runs SQL in the LOCAL test database through the compose container. Never point this at a real database. All statements of one call are one
 * transaction: a person and his membership are only stored together (V34).
 */
export function sql(statement: string): string {
  if (/^hsp$/.test(DATABASE)) throw new Error('The browser tests must not use the database "hsp"');
  return execFileSync(
    'docker',
    ['exec', '-i', CONTAINER, 'psql', '-U', 'hsp', '-d', DATABASE, '-Atq', '-v', 'ON_ERROR_STOP=1', '-1', '-f', '-'],
    {
      input: statement,
      encoding: 'utf8',
    },
  ).trim();
}

/**
 * Forgets the login codes and the wrong-code counters of every number (BR-6: one code a minute and a few an hour, and
 * wrong codes per connection; F-025: ten codes an hour to one mailbox, and 50 administrative actions an hour of one Society Admin: all specs
 * share him). One place for every spec that only needs to be logged in (F-003/BUG-12): the specs that test
 * the limits themselves log in with `logInWithCode` and decide for themselves when to clear.
 */
export function clearLoginLimits() {
  sql(
    'DELETE FROM login_code; DELETE FROM login_failure; DELETE FROM mail_address_attempt; DELETE FROM action_attempt;',
  );
}
