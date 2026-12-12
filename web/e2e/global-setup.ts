import { readFileSync } from 'node:fs';
import path from 'node:path';
import { sql } from './db';

/** Every run starts from the same data: the resident and the six QA people of the seed files exist, the first admin is invited, no sessions, no codes. Skip with E2E_SKIP_RESET=1. */
export default function globalSetup() {
  if (process.env.E2E_SKIP_RESET) return;
  for (const file of ['seed-resident.sql', 'seed-qa-people.sql', 'reset.sql'])
    sql(readFileSync(path.resolve(import.meta.dirname, file), 'utf8'));
}
