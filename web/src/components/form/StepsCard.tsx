import type { ReactNode } from 'react';
import { Card, CardContent } from '@/components/ui/card';

/** One step of a page that goes from top to bottom (import of flats, upload of a statement): a card with the numbered heading and what belongs to the step. */
export function StepsCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Card>
      <CardContent className="space-y-3 pt-6">
        <h2 className="text-lg font-medium">{title}</h2>
        {children}
      </CardContent>
    </Card>
  );
}
