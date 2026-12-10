'use client';

import { useHealth } from '@hsp/shared/api';
import { LANGUAGES } from '@hsp/shared/i18n';
import type { LanguageCode } from '@hsp/shared/constants';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { detectLanguage, saveLanguage } from '@/lib/i18n';

/** F-001 starter screen: app name, API status through the generated client, version, language switch, Devanagari line. */
export function StarterStatus() {
  const { t, i18n } = useTranslation();
  const health = useHealth(useHspClient());

  useEffect(() => {
    void i18n.changeLanguage(detectLanguage());
  }, [i18n]);

  const state = health.isPending ? 'checking' : health.isError ? 'unreachable' : 'connected';
  const variant = state === 'connected' ? 'default' : state === 'unreachable' ? 'destructive' : 'secondary';

  return (
    <Card className="w-full">
      <CardHeader>
        <CardTitle className="text-2xl">{t('app.name')}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <div className="flex items-center gap-2">
          <span>{t('status.api')}:</span>
          <Badge variant={variant} data-testid="api-status">
            {t(`status.${state}`)}
          </Badge>
        </div>
        <div>
          {t('starter.version')}:{' '}
          <span data-testid="app-version">{process.env.NEXT_PUBLIC_APP_VERSION ?? '0.1.0'}</span>
        </div>
        <div className="flex items-center gap-2">
          <span>{t('starter.language')}:</span>
          <Select
            value={i18n.resolvedLanguage ?? 'en'}
            onValueChange={(code) => {
              saveLanguage(code as LanguageCode);
              void i18n.changeLanguage(code);
            }}
          >
            <SelectTrigger aria-label={t('starter.language')}>
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {LANGUAGES.map((l) => (
                <SelectItem key={l.code} value={l.code}>
                  {l.nativeName}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <p data-testid="devanagari-line" className="text-lg">
          {t('test.devanagari')}
        </p>
      </CardContent>
    </Card>
  );
}
