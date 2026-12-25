'use client';

import { ResidentComplaint } from './ResidentComplaint';

/** S-57: one complaint. */
export function ComplaintScreen({ id }: { id: string }) {
  return <ResidentComplaint id={id} />;
}
