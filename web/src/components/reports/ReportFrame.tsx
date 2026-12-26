'use client';

import Link from 'next/link';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { buttonVariants } from '@/components/ui/button';

/** The frame of a report: its title, the way back to the list of reports, the chooser of its period and the buttons for its files. */
export function ReportFrame({
  title,
  chooser,
  files,
  children,
}: {
  title: string;
  chooser: ReactNode;
  files: ReactNode;
  children: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">{title}</h1>
        <Link href="/reports" className={buttonVariants({ variant: 'outline' })}>
          {t('reports.back')}
        </Link>
      </div>
      <div className="sm:max-w-xs">{chooser}</div>
      {files}
      {children}
    </section>
  );
}
