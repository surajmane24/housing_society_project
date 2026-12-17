import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useForm } from 'react-hook-form';
import { describe, expect, it } from 'vitest';
import { DateField } from './DateField';

function Form() {
  const form = useForm({ defaultValues: { day: '2026-12-10', other: '' } });
  return (
    <form>
      <DateField id="day" label="Day" {...form.register('day')} />
      <DateField id="other" label="Other" {...form.register('other')} />
    </form>
  );
}

describe('DateField (F-003/BUG-6)', () => {
  it('writes the chosen day as 10-Dec-2026, whatever order the browser shows, and keeps the ISO value', async () => {
    render(<Form />);
    expect(await screen.findByText('10-Dec-2026')).toBeInTheDocument();
    expect(screen.getByLabelText('Day')).toHaveValue('2026-12-10');
    expect(screen.getByLabelText('Other')).toHaveValue('');
    await userEvent.setup().type(screen.getByLabelText('Other'), '2026-01-05');
    expect(await screen.findByText('05-Jan-2026')).toBeInTheDocument();
    expect(screen.getByLabelText('Other')).toHaveValue('2026-01-05');
  });
});
