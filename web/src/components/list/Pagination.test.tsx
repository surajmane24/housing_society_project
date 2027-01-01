import { screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { renderApp } from '@/test/renderApp';
import { Pagination } from './Pagination';

it.each([
  [1, '1 entry'],
  [2, '2 entries'],
])('%i: "%s" (B-133)', (totalItems, text) => {
  renderApp(<Pagination page={0} size={20} totalItems={totalItems} onPage={vi.fn()} />, {
    fetch: (() => Promise.reject(new Error('no network'))) as unknown as typeof fetch,
  });
  expect(screen.getByTestId('list-count')).toHaveTextContent(new RegExp(`^${text}$`));
});
