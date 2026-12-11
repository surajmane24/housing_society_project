'use client';

import { useTranslation } from 'react-i18next';

export function PeoplePlaceholder() {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('people.title')}</h1>
      <p className="text-muted-foreground">{t('people.comingSoon')}</p>
    </section>
  );
}
