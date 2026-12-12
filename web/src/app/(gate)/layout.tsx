import type { ReactNode } from 'react';
import { RequireSession } from '@/components/layout/RequireSession';

/** Pages that need a session but have no menu: the welcome step. */
export default function GateLayout({ children }: { children: ReactNode }) {
  return <RequireSession>{children}</RequireSession>;
}
