import type { ReactNode } from 'react';
import { AppShell } from '@/components/layout/AppShell';
import { RequireSession } from '@/components/layout/RequireSession';

export default function AppLayout({ children }: { children: ReactNode }) {
  return (
    <RequireSession>
      <AppShell>{children}</AppShell>
    </RequireSession>
  );
}
