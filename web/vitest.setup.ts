import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, beforeEach, vi } from 'vitest';

vi.mock('next/navigation', async () => {
  const { router, nav } = await import('./src/test/navigation');
  return { useRouter: () => router, usePathname: () => nav.pathname };
});

beforeEach(async () => {
  const { router, nav } = await import('./src/test/navigation');
  Object.values(router).forEach((fn) => fn.mockClear());
  nav.pathname = '/';
});

afterEach(() => {
  cleanup();
  window.localStorage.clear();
});

// Radix Select needs these browser APIs, which jsdom does not have.
Element.prototype.hasPointerCapture ??= () => false;
Element.prototype.setPointerCapture ??= () => {};
Element.prototype.releasePointerCapture ??= () => {};
Element.prototype.scrollIntoView ??= () => {};
