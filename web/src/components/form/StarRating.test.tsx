import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { fakeServer, renderApp } from '@/test/renderApp';
import { StarRating, Stars } from './StarRating';

function Form({ optional = false }: { optional?: boolean }) {
  const [stars, setStars] = useState(0);
  return <StarRating legend="Rating" value={stars} onChange={setStars} optional={optional} />;
}
const show = (ui: React.ReactElement) => renderApp(ui, { fetch: fakeServer({}).fetch });

describe('StarRating (F-009 AC-12.1)', () => {
  it('has five choices with words, none chosen at the start', () => {
    show(<Form />);
    expect(screen.getByRole('group', { name: 'Rating' })).toBeInTheDocument();
    expect(screen.getAllByRole('radio').map((r) => r.getAttribute('aria-label'))).toEqual([
      '1 star',
      '2 stars',
      '3 stars',
      '4 stars',
      '5 stars',
    ]);
    for (const radio of screen.getAllByRole('radio')) expect(radio).not.toBeChecked();
    expect(screen.getByTestId('stars-chosen')).toHaveTextContent('No rating');
  });

  it('works with the keyboard alone and says the choice as words', async () => {
    show(<Form />);
    await userEvent.tab();
    await userEvent.keyboard(' ');
    await userEvent.keyboard('{ArrowRight}{ArrowRight}');
    expect(screen.getByRole('radio', { name: '3 stars' })).toBeChecked();
    expect(screen.getByTestId('stars-chosen')).toHaveTextContent('3 of 5 stars');
  });

  it('can be taken back only where it may be left out', async () => {
    const { unmount } = show(<Form optional />);
    await userEvent.click(screen.getByRole('radio', { name: '2 stars' }));
    await userEvent.click(screen.getByRole('button', { name: 'No rating' }));
    expect(screen.getByRole('radio', { name: '2 stars' })).not.toBeChecked();
    unmount();
    show(<Form />);
    await userEvent.click(screen.getByRole('radio', { name: '2 stars' }));
    expect(screen.queryByRole('button', { name: 'No rating' })).toBeNull();
  });

  it('a rating that was given is written as words too', () => {
    show(<Stars stars={4} />);
    expect(screen.getByText('4 of 5 stars')).toBeInTheDocument();
    expect(screen.getByText('★★★★☆')).toHaveAttribute('aria-hidden', 'true');
  });
});
