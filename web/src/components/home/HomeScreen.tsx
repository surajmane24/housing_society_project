'use client';

import { useMe } from '@hsp/shared/api';
import { visibleMenu } from '@hsp/shared/auth';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { NoEmailNotice } from '@/components/home/NoEmailNotice';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

/** S-4: name, society, roles and the menu of what this person may use (AC-1.2, 3.2, 4.5). */
export function HomeScreen() {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  if (!me) return null;
  const items = visibleMenu(me.permissions, { platform: 'web', hasFlat: me.flatLabels.length > 0 }).filter(
    (i) => i.path !== '/',
  );
  return (
    <section className="flex flex-col gap-6">
      <h1 className="text-2xl font-semibold" data-testid="greeting">
        {t('home.greeting', { name: me.name })}
      </h1>
      <NoEmailNotice me={me} />
      <Card>
        <CardContent className="grid gap-3 sm:grid-cols-2">
          <div>
            <div className="text-muted-foreground text-sm">{t('home.society')}</div>
            <div className="font-medium" data-testid="home-society">
              {me.society.name}
            </div>
          </div>
          <div>
            <div className="text-muted-foreground text-sm">{t('home.roles')}</div>
            <div className="font-medium" data-testid="home-roles">
              {me.roles.map((r) => t(`roles.${r}`)).join(', ')}
            </div>
          </div>
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>{t('home.menu')}</CardTitle>
        </CardHeader>
        <CardContent>
          <ul className="grid gap-2 sm:grid-cols-2">
            {items.map((item) => (
              <li key={item.path}>
                <Link href={item.path} className="hover:bg-secondary block rounded-md border px-4 py-3 font-medium">
                  {t(item.labelKey)}
                </Link>
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </section>
  );
}
