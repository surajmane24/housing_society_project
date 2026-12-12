import { z } from 'zod';

// zod tries `new Function` once to speed up parsing, which a browser with a strict content security policy reports as
// an error (AC-8.1). jitless switches that attempt off. It must run BEFORE the first schema is built, so every schema
// file imports `z` from here, not from 'zod'. (A `z.config` call placed after `export * from` lines in index.ts runs too
// late, because those modules are evaluated first. A browser test found this.)
z.config({ jitless: true });

export { z };
