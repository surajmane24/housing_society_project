// @vitest-environment jsdom
import { act, renderHook } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useSearchText } from './useSearchText';

/** A list that keeps the filter and gives it back to the field, as every list screen does. */
function open(start = '') {
  const sent: string[] = [];
  const { result } = renderHook(() => {
    const [value, setValue] = useState(start);
    const [text, setText] = useSearchText(value, (v) => {
      sent.push(v);
      setValue(v);
    });
    return { value, setValue, text, setText };
  });
  return { result, sent, wait: (ms: number) => act(() => vi.advanceTimersByTime(ms)) };
}

describe('useSearchText', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('gives the text to the list 300 ms after the last key', () => {
    const { result, sent, wait } = open();
    act(() => result.current.setText('a'));
    wait(200);
    act(() => result.current.setText('ab'));
    wait(299);
    expect(sent).toEqual([]);
    wait(1);
    expect(sent).toEqual(['ab']);
    expect(result.current).toMatchObject({ value: 'ab', text: 'ab' });
    wait(1000);
    expect(sent).toEqual(['ab']);
  });

  it('keeps a key that is pressed while the list takes over the text before it', () => {
    const { result, sent, wait } = open();
    act(() => result.current.setText('ab'));
    act(() => {
      vi.advanceTimersByTime(300); // the list gets "ab" ...
      result.current.setText('abc'); // ... and "c" is typed before "ab" is back in the field
    });
    expect(result.current).toMatchObject({ value: 'ab', text: 'abc' });
    wait(300);
    expect(sent).toEqual(['ab', 'abc']);
    expect(result.current).toMatchObject({ value: 'abc', text: 'abc' });
  });

  it('shows a value that the list sets itself: "Clear filters", and the same text again after it', () => {
    const { result, sent, wait } = open('gate');
    expect(result.current.text).toBe('gate');
    act(() => result.current.setText('gates'));
    wait(300);
    act(() => result.current.setValue(''));
    expect(result.current.text).toBe('');
    act(() => result.current.setValue('gates'));
    expect(result.current.text).toBe('gates');
    wait(1000);
    expect(sent).toEqual(['gates']);
  });
});
