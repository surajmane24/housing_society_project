import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { expect, it, vi } from 'vitest';
import { fakeServer, renderApp } from '@/test/renderApp';
import { FormDialog } from './FormDialog';

function Harness({
  onConfirm,
  ...state
}: {
  onConfirm: () => void;
  busy?: boolean;
  blocked?: boolean;
  failure?: string;
}) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button onClick={() => setOpen(true)}>Open it</button>
      {open && (
        <FormDialog
          title="A title"
          text="A text"
          confirmLabel="Do it"
          onConfirm={onConfirm}
          onClose={() => setOpen(false)}
          {...state}
        >
          <input aria-label="Field" />
        </FormDialog>
      )}
    </>
  );
}
const show = async (state = {}) => {
  const onConfirm = vi.fn();
  renderApp(<Harness onConfirm={onConfirm} {...state} />, { fetch: fakeServer({}).fetch });
  await userEvent.click(await screen.findByRole('button', { name: 'Open it' }));
  return onConfirm;
};

it('confirms with the button and with Enter, stays open, and gives the focus back to its opener', async () => {
  const onConfirm = await show();
  expect(screen.getByRole('alertdialog', { name: 'A title' })).toHaveAccessibleDescription('A text');
  await userEvent.type(screen.getByLabelText('Field'), 'x{Enter}');
  await userEvent.click(screen.getByRole('button', { name: 'Do it' }));
  expect(onConfirm).toHaveBeenCalledTimes(2);
  await userEvent.keyboard('{Escape}');
  expect(screen.queryByRole('alertdialog')).toBeNull();
  expect(screen.getByRole('button', { name: 'Open it' })).toHaveFocus();
});
it.each([{ busy: true }, { blocked: true, failure: 'Not any more' }])('cannot be confirmed: %o', async (state) => {
  const onConfirm = await show(state);
  await userEvent.type(screen.getByLabelText('Field'), 'x{Enter}');
  expect(screen.getByRole('button', { name: 'Do it' })).toBeDisabled();
  expect(onConfirm).not.toHaveBeenCalled();
  if (state.failure) expect(screen.getByRole('alert')).toHaveTextContent(state.failure);
});
