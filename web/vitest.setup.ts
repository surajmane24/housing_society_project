import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach, beforeEach, vi } from 'vitest';

// findBy and waitFor wait up to 1 second by default; with 16 test files rendering at once that is not enough for the first render of a
// screen (ChargeHeadsScreen, LinkForms, BillsListScreen failed with the page still loading). The assertions themselves are unchanged.
configure({ asyncUtilTimeout: 5000 });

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
