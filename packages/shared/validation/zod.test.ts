import { describe, expect, it, vi } from 'vitest';

describe('zod without eval (AC-8.1)', () => {
  it('never tries `new Function` while the schemas of the package are built and used', async () => {
    vi.resetModules();
    const original = globalThis.Function;
    const calls: unknown[][] = [];
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    (globalThis as any).Function = new Proxy(original, {
      apply: (target, thisArg, args) => (calls.push(args), Reflect.apply(target, thisArg, args)),
      construct: (target, args, newTarget) => (calls.push(args), Reflect.construct(target, args, newTarget)),
    });
    try {
      const validation = await import('./index');
      expect(validation.profileSchema.safeParse({ name: 'Asha', language: 'en' }).success).toBe(true);
      expect(validation.mobileSchema.safeParse('9876543210').success).toBe(true);
      expect(validation.pageQuerySchema.safeParse({ page: 0, size: 20 }).success).toBe(true);
    } finally {
      globalThis.Function = original;
    }
    expect(calls).toEqual([]);
  });
});
