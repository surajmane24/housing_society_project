import { vi } from 'vitest';

/** The stand-in for `next/navigation` in tests (see vitest.setup.ts). Set `nav.pathname` before rendering. */
export const router = { replace: vi.fn(), push: vi.fn(), back: vi.fn(), refresh: vi.fn(), prefetch: vi.fn() };
export const nav = { pathname: '/' };
