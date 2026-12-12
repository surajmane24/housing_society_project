import { useCallback, useEffect, useRef, useState } from 'react';

/** `0:42` for 42 seconds, `1:05` for 65. */
export function formatCountdown(totalSeconds: number): string {
  const s = Math.max(0, Math.ceil(totalSeconds));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

/**
 * A countdown in whole seconds for "Send again in 0:42" (AC-1.7). `start(seconds)` begins a new one and `remaining` is 0
 * when it is over. It counts against the clock, not against the timer ticks, so a phone that slept shows the right time.
 */
export function useCountdown(now: () => number = Date.now): { remaining: number; start: (seconds: number) => void } {
  const [deadline, setDeadline] = useState<number | null>(null);
  const [remaining, setRemaining] = useState(0);
  const nowRef = useRef(now);
  nowRef.current = now;

  useEffect(() => {
    if (deadline === null) return;
    const tick = () => {
      const left = Math.max(0, Math.ceil((deadline - nowRef.current()) / 1000));
      setRemaining(left);
      if (left === 0) setDeadline(null);
    };
    tick();
    const handle = setInterval(tick, 500);
    return () => clearInterval(handle);
  }, [deadline]);

  const start = useCallback((seconds: number) => {
    setRemaining(Math.max(0, Math.ceil(seconds)));
    setDeadline(nowRef.current() + Math.max(0, seconds) * 1000);
  }, []);

  return { remaining, start };
}
