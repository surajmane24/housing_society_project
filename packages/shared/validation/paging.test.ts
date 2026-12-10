import { describe, expect, it } from 'vitest';
import { pageQuerySchema } from './paging';

describe('pageQuerySchema (AC-5.4 mirror)', () => {
  it('applies defaults', () => expect(pageQuerySchema.parse({})).toEqual({ page: 0, size: 20 }));
  it('accepts size 1 and 100', () => {
    expect(pageQuerySchema.parse({ size: 1 }).size).toBe(1);
    expect(pageQuerySchema.parse({ size: 100 }).size).toBe(100);
  });
  it.each([{ size: 0 }, { size: 101 }, { size: 1000 }, { page: -1 }, { page: 1.5 }, { sort: ['name;drop'] }])(
    'rejects %j',
    (input) => {
      expect(pageQuerySchema.safeParse(input).success).toBe(false);
    },
  );
  it('accepts sort with direction', () => {
    expect(pageQuerySchema.parse({ sort: ['name,asc', 'createdAt,desc', 'amount'] }).sort).toHaveLength(3);
  });
});
