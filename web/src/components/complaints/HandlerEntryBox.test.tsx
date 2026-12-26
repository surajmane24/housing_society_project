import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { handled, HANDLER_URL, handler, OPEN_ACTIONS } from './complaintTestData';
import { HandlerEntryBox } from './HandlerEntryBox';

const ENTRIES = `POST ${HANDLER_URL}/entries`;
function open(answer: () => Response = () => json(handled()), actions: object = OPEN_ACTIONS) {
  const s = fakeServer({ 'GET /api/v1/me': () => json(handler), [ENTRIES]: answer });
  renderApp(<HandlerEntryBox complaint={handled({ actions })} />, { fetch: s.fetch });
  return s;
}
const bodies = (s: ReturnType<typeof open>) => s.calls.filter((c) => c.key === ENTRIES).map((c) => c.body);
const note = () => screen.getByRole('radio', { name: 'Internal note' });
const reply = () => screen.getByRole('radio', { name: 'Reply to the resident' });

describe('where a handler writes (F-009 AC-10.3, AC-10.4)', () => {
  it('starts as "Internal note": the choice, the text above the field and the button say so', async () => {
    const s = open();
    expect(note()).toBeChecked();
    expect(reply()).not.toBeChecked();
    // the mark is a text, not only a colour
    expect(note()).toHaveAccessibleDescription('Internal note: the resident cannot see this');
    const field = screen.getByLabelText('Text of the internal note');
    expect(field).toHaveAccessibleDescription('Internal note: the resident cannot see this');
    expect(screen.queryByRole('button', { name: 'Send to the resident' })).toBeNull();
    fireEvent.change(field, { target: { value: 'Call the <b>plumber</b>' } });
    await userEvent.click(screen.getByRole('button', { name: 'Save note' }));
    expect(await screen.findByText('The internal note was saved.')).toBeInTheDocument();
    expect(bodies(s)).toEqual([{ kind: 'NOTE', text: 'Call the <b>plumber</b>', photoIds: [] }]);
  });

  it('"Reply to the resident" looks different and the button reads "Send to the resident"', async () => {
    const s = open();
    const look = screen.getByTestId('entry-box').className;
    await userEvent.click(reply());
    expect(screen.getByTestId('entry-box').className).not.toBe(look);
    expect(screen.queryByRole('button', { name: 'Save note' })).toBeNull();
    const field = screen.getByLabelText('Text for the resident');
    expect(field).toHaveAccessibleDescription('The resident reads this and gets a message.');
    fireEvent.change(field, { target: { value: 'We come today' } });
    await userEvent.click(screen.getByRole('button', { name: 'Send to the resident' }));
    expect(await screen.findByText('Your reply was sent to the resident.')).toBeInTheDocument();
    expect(bodies(s)).toEqual([{ kind: 'REPLY', text: 'We come today', photoIds: [] }]);
  });

  it('after a reply the next text is an internal note again', async () => {
    const s = open();
    await userEvent.click(reply());
    fireEvent.change(screen.getByLabelText('Text for the resident'), { target: { value: 'We come today' } });
    await userEvent.click(screen.getByRole('button', { name: 'Send to the resident' }));
    await screen.findByText('Your reply was sent to the resident.');
    expect(note()).toBeChecked();
    fireEvent.change(screen.getByLabelText('Text of the internal note'), { target: { value: 'He was angry' } });
    await userEvent.click(screen.getByRole('button', { name: 'Save note' }));
    await waitFor(() => expect(bodies(s)).toHaveLength(2));
    expect(bodies(s)[1]).toMatchObject({ kind: 'NOTE' });
  });

  it('a change of the choice keeps the text, and a refusal keeps the text and the choice', async () => {
    const s = open(() => problem(409, 'COMPLAINT_COMMENT_RATE', { retryAfterSeconds: 60 }));
    fireEvent.change(screen.getByLabelText('Text of the internal note'), { target: { value: 'Hello' } });
    await userEvent.click(reply());
    expect(screen.getByLabelText('Text for the resident')).toHaveValue('Hello');
    await userEvent.click(screen.getByRole('button', { name: 'Send to the resident' }));
    expect(await screen.findByText(/^Too many comments\. Try again after /)).toBeInTheDocument();
    expect(reply()).toBeChecked();
    expect(screen.getByLabelText('Text for the resident')).toHaveValue('Hello');
    expect(bodies(s)).toHaveLength(1);
  });

  it('on a closed complaint only a note is possible (AC-10.6)', async () => {
    const s = open(undefined, {});
    expect(reply()).toBeDisabled();
    expect(reply()).toHaveAccessibleDescription('This complaint is closed.');
    fireEvent.change(screen.getByLabelText('Text of the internal note'), { target: { value: 'For later' } });
    await userEvent.click(screen.getByRole('button', { name: 'Save note' }));
    await waitFor(() => expect(bodies(s)).toEqual([{ kind: 'NOTE', text: 'For later', photoIds: [] }]));
  });
});
