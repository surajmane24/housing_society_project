// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { expect, it } from 'vitest';
import { PICTURES_AT_ONCE } from '../atOnce';
import { useFilePicture } from './files';

/** AC-B107.5: a complaint with three photos and nine comments of two photos each, the screen with the most pictures. */
it('a screen with 21 pictures loads a few at a time and shows all of them', async () => {
  const queryClient = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  let now = 0;
  let most = 0;
  const load = async () => {
    now += 1;
    most = Math.max(most, now);
    await new Promise((r) => setTimeout(r, 5));
    now -= 1;
    return { blob: new Blob(['x']), fileName: 'a.jpg' };
  };
  const shown = Array.from({ length: 21 }, (_, i) =>
    renderHook(() => useFilePicture(['complaint', String(i)], 'JPEG', load), { wrapper }),
  );
  for (const picture of shown) await waitFor(() => expect(picture.result.current.data).toMatch(/^data:/));
  expect(most).toBe(PICTURES_AT_ONCE);
});
