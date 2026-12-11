import { z } from './zod';
import { PAGE_SIZE_DEFAULT, PAGE_SIZE_MAX } from '../constants';

/** Same rules as the backend `PageQuery` (AC-5.4): page is 0-based, size 1..100, no silent clamping. */
export const pageQuerySchema = z.object({
  page: z.number().int().min(0).default(0),
  size: z.number().int().min(1).max(PAGE_SIZE_MAX).default(PAGE_SIZE_DEFAULT),
  sort: z.array(z.string().regex(/^[A-Za-z][A-Za-z0-9_.]*(,(asc|desc))?$/i)).optional(),
});
export type PageQueryInput = z.input<typeof pageQuerySchema>;
export type PageQuery = z.output<typeof pageQuerySchema>;
