import { describe, expect, it } from 'vitest';
import { formatArea } from './area';

describe('formatArea', () => {
  it('adds the unit and keeps the text of the server', () => {
    expect(formatArea('850.00')).toBe('850.00 sq.ft');
    expect(formatArea('0.01')).toBe('0.01 sq.ft');
  });
});
