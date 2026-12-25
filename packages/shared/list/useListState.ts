import { useCallback, useMemo, useState } from 'react';
import { PAGE_SIZE_DEFAULT } from '../constants';

export interface ListState<F extends Record<string, string>> {
  /** The text filters (search, role, status ...). An empty string means "no filter". */
  filters: F;
  /** 0-based. */
  page: number;
  /** `field,asc` or `field,desc`; undefined = the default order of the server. */
  sort: string | undefined;
}

/**
 * The state of every list screen, the same on web and mobile (design section 2): filters, page and sort. A change of a
 * filter or of the sort goes back to the first page. The screens only draw it; the data comes from a query hook that
 * takes `query` (empty filters are left out, so the address of the call stays short).
 */
export function useListState<F extends Record<string, string>>(
  initial: F,
  options: {
    defaultSort?: string;
    size?: number;
    /** The filters of the list as it opens from the menu, when `initial` comes from a link: "Clear filters" goes back to these. */
    base?: F;
  } = {},
) {
  const [state, setState] = useState<ListState<F>>({ filters: initial, page: 0, sort: options.defaultSort });
  const size = options.size ?? PAGE_SIZE_DEFAULT;
  const base = options.base;

  const setFilter = useCallback(<K extends keyof F>(name: K, value: F[K]) => {
    setState((s) => ({ ...s, filters: { ...s.filters, [name]: value }, page: 0 }));
  }, []);
  /** All filters at once, for a press that means "exactly these" (the numbers above a list). */
  const setFilters = useCallback((filters: F) => setState((s) => ({ ...s, filters, page: 0 })), []);
  const setPage = useCallback((page: number) => setState((s) => ({ ...s, page: Math.max(0, page) })), []);
  const setSort = useCallback((sort: string | undefined) => setState((s) => ({ ...s, sort, page: 0 })), []);
  const reset = useCallback(
    () => setState({ filters: base ?? initial, page: 0, sort: options.defaultSort }),
    [base, initial, options.defaultSort],
  );

  const query = useMemo(
    () => ({
      ...(Object.fromEntries(Object.entries(state.filters).filter(([, v]) => v.trim() !== '')) as Partial<F>),
      ...(state.page > 0 ? { page: state.page } : {}),
      size,
      ...(state.sort ? { sort: state.sort } : {}),
    }),
    [state, size],
  );
  const hasFilters = Object.entries(state.filters).some(([name, v]) => v.trim() !== (base?.[name] ?? ''));
  return { ...state, size, query, hasFilters, setFilter, setFilters, setPage, setSort, reset };
}

/** Flips `name,asc` to `name,desc` and back; another field starts ascending. Used by the sort buttons of both apps. */
export function nextSort(current: string | undefined, field: string): string {
  return current === `${field},asc` ? `${field},desc` : `${field},asc`;
}

/** The page numbers around the current one for a pager: total pages from the total count (the server counts). */
export function pageCount(totalItems: number, size: number): number {
  return Math.max(1, Math.ceil(totalItems / size));
}
