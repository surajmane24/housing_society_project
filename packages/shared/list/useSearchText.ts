import { useEffect, useState } from 'react';

const WAIT_MS = 300;

/**
 * The text of a search field, the same on web and mobile: the list gets it 300 ms after the last key, not on every letter, and a value that
 * the list sets itself ("Clear filters") is shown. The text the field has just given to the list comes back as `value`; that echo never
 * overwrites the field, or a key pressed in the meantime would be lost.
 */
export function useSearchText(value: string, onChange: (text: string) => void) {
  const [text, setText] = useState(value);
  const [seen, setSeen] = useState(value);
  const [sent, setSent] = useState(value);
  if (value !== seen) {
    setSeen(value);
    if (value !== sent) {
      setSent(value);
      setText(value);
    }
  }
  useEffect(() => {
    if (text === value) return;
    const timer = setTimeout(() => {
      setSent(text);
      onChange(text);
    }, WAIT_MS);
    return () => clearTimeout(timer);
  }, [text, value, onChange]);
  return [text, setText] as const;
}
