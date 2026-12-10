import { z } from 'zod';

// zod tries `new Function` once to speed up parsing, which a browser with a strict content security policy reports as
// an error (AC-8.1). jitless switches that attempt off. It must run before the first schema is used.
z.config({ jitless: true });

export * from './paging';
export * from './mobile';
