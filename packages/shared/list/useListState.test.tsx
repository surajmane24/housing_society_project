// @vitest-environment jsdom
import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { nextSort, pageCount, useListState } from './useListState';

describe('useListState', () => {
  const initial = { search: '', role: '', status: '' };

  it('leaves empty filters out of the query and keeps the default sort and size', () => {
    const { result } = renderHook(() => useListState(initial, { defaultSort: 'name,asc' }));
    expect(result.current.query).toEqual({ size: 20, sort: 'name,asc' });
    expect(result.current.hasFilters).toBe(false);
  });

  it('a filter goes back to the first page; the page changes alone', () => {
    const { result } = renderHook(() => useListState(initial));
    act(() => result.current.setPage(3));
    expect(result.current.query).toMatchObject({ page: 3 });
    act(() => result.current.setFilter('role', 'OWNER'));
    expect(result.current.page).toBe(0);
    expect(result.current.query).toEqual({ role: 'OWNER', size: 20 });
    expect(result.current.hasFilters).toBe(true);
  });

  it('a new sort goes back to the first page and never goes below page 0', () => {
    const { result } = renderHook(() => useListState(initial, { size: 5 }));
    act(() => result.current.setPage(2));
    act(() => result.current.setSort('invitedAt,desc'));
    expect(result.current.query).toEqual({ size: 5, sort: 'invitedAt,desc' });
    act(() => result.current.setPage(-4));
    expect(result.current.page).toBe(0);
  });

  it('a list opened from a link goes back to its own base filters', () => {
    const base = { month: '2026-12', category: '' };
    const linked = { month: '2026-10', category: 'WATER' };
    const { result } = renderHook(() => useListState(linked, { base }));
    expect(result.current.query).toMatchObject(linked);
    expect(result.current.hasFilters).toBe(true);
    act(() => result.current.reset());
    expect(result.current.filters).toEqual(base);
    expect(result.current.hasFilters).toBe(false);
    act(() => result.current.setFilter('month', ''));
    expect(result.current.hasFilters).toBe(true);
  });

  it('reset clears the filters', () => {
    const { result } = renderHook(() => useListState(initial));
    act(() => result.current.setFilter('search', 'meera'));
    act(() => result.current.reset());
    expect(result.current.filters).toEqual(initial);
  });

  it('nextSort flips the direction and pageCount rounds up', () => {
    expect(nextSort(undefined, 'name')).toBe('name,asc');
    expect(nextSort('name,asc', 'name')).toBe('name,desc');
    expect(nextSort('name,desc', 'name')).toBe('name,asc');
    expect(nextSort('flatLabel,asc', 'name')).toBe('name,asc');
    expect(pageCount(0, 20)).toBe(1);
    expect(pageCount(41, 20)).toBe(3);
  });
});
