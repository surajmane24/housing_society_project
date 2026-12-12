'use client';

import { use } from 'react';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { PersonScreen } from '@/components/people/PersonScreen';

/** S-7: one person, with the changes an admin may make (AC-6.2 to 6.7). */
export default function PersonPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  return (
    <RequirePermission permission="PEOPLE_VIEW">
      <PersonScreen id={id} />
    </RequirePermission>
  );
}
