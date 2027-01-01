import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, it, vi } from 'vitest';
import { CountTabs } from './CountTabs';

it('names each part with its number, marks the one that is shown and tells which one was pressed', async () => {
  const onChange = vi.fn();
  const tabs = [
    { key: 'A', label: 'Open', count: 3 },
    { key: 'B', label: 'Done', count: 0 },
  ] as const;
  render(<CountTabs label="By state" tabs={tabs} value="A" onChange={onChange} />);
  expect(screen.getByRole('group', { name: 'By state' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Open 3' })).toHaveAttribute('aria-pressed', 'true');
  expect(screen.getByRole('button', { name: 'Done 0' })).toHaveAttribute('aria-pressed', 'false');
  await userEvent.tab();
  await userEvent.tab();
  await userEvent.keyboard('{Enter}');
  expect(onChange).toHaveBeenCalledExactlyOnceWith('B');
});
