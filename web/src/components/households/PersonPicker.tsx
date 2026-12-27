'use client';

import { usePeople, type PersonListItem } from '@hsp/shared/api';
import type { PersonChoiceInput } from '@hsp/shared/validation';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';

/**
 * The person of a link (design 6.2, S-14): somebody who is in HSP already, found by name or number, or a new person by name,
 * mobile number and e-mail address (F-025 AC-6.2; an existing person keeps his address). Used by every household form. A deactivated person can be chosen with the box "give access back"; the server
 * decides again (it refuses a person of another society and people who cannot be linked).
 */
export function PersonPicker({
  id,
  value,
  onChange,
  error,
  errors,
}: {
  id: string;
  value: PersonChoiceInput;
  onChange: (value: PersonChoiceInput) => void;
  /** The error of the whole choice (neither or both given). */
  error?: string | undefined;
  /** Errors of the name, the number and the address of a new person. */
  errors?: { name?: string | undefined; mobile?: string | undefined; email?: string | undefined };
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [mode, setMode] = useState<'existing' | 'new'>(value.name || value.mobile || value.email ? 'new' : 'existing');
  const [text, setText] = useState('');
  const [search, setSearch] = useState('');
  const [chosen, setChosen] = useState<PersonListItem | null>(null);
  useEffect(() => {
    const timer = setTimeout(() => setSearch(text.trim()), 300);
    return () => clearTimeout(timer);
  }, [text]);
  const results = usePeople(client, { search, size: 5 }, mode === 'existing' && !chosen && search.length >= 2);

  const switchTo = (next: 'existing' | 'new') => {
    setMode(next);
    setChosen(null);
    onChange({});
  };

  return (
    <fieldset className="flex flex-col gap-3" aria-describedby={error ? `${id}-error` : undefined}>
      <legend className="mb-1 text-sm leading-none font-medium">{t('households.picker.label')}</legend>
      <div className="flex flex-wrap gap-2">
        <Button
          type="button"
          size="sm"
          variant={mode === 'existing' ? 'default' : 'outline'}
          onClick={() => switchTo('existing')}
        >
          {t('households.picker.useExisting')}
        </Button>
        <Button
          type="button"
          size="sm"
          variant={mode === 'new' ? 'default' : 'outline'}
          onClick={() => switchTo('new')}
        >
          {t('households.picker.useNew')}
        </Button>
      </div>
      {mode === 'existing' && chosen && (
        <div className="flex flex-col gap-2">
          <p className="flex flex-wrap items-center gap-3" data-testid={`${id}-chosen`}>
            <span>{t('households.picker.chosen', { name: chosen.name })}</span>
            <span className="text-muted-foreground text-sm">{chosen.maskedMobile}</span>
            <Button type="button" size="sm" variant="outline" onClick={() => switchTo('existing')}>
              {t('households.picker.change')}
            </Button>
          </p>
          {chosen.status === 'DEACTIVATED' && (
            <label className="flex items-center gap-2 text-sm">
              <input
                type="checkbox"
                checked={Boolean(value.reactivate)}
                onChange={(e) => onChange({ memberId: chosen.id, reactivate: e.target.checked })}
              />
              {t('households.picker.reactivate')}
            </label>
          )}
        </div>
      )}
      {mode === 'existing' && !chosen && (
        <div className="flex flex-col gap-2">
          <TextField
            id={`${id}-search`}
            label={t('households.picker.search')}
            placeholder={t('households.picker.searchPlaceholder')}
            value={text}
            autoComplete="off"
            maxLength={100}
            onChange={(e) => setText(e.target.value)}
          />
          {search.length >= 2 && results.data && results.data.items.length === 0 && (
            <p className="text-muted-foreground text-sm">{t('households.picker.noResult')}</p>
          )}
          <ul className="flex flex-col gap-1">
            {(results.data?.items ?? []).map((p) => (
              <li key={p.id}>
                <Button
                  type="button"
                  variant="outline"
                  className="h-auto w-full justify-start py-2 text-left whitespace-normal"
                  onClick={() => {
                    setChosen(p);
                    onChange({ memberId: p.id });
                  }}
                >
                  <span className="font-medium">{p.name}</span>
                  <span className="text-muted-foreground ml-3 text-sm">{p.maskedMobile}</span>
                </Button>
              </li>
            ))}
          </ul>
        </div>
      )}
      {mode === 'new' && (
        <div className="grid gap-3 sm:grid-cols-2">
          <TextField
            id={`${id}-name`}
            label={t('households.picker.name')}
            autoComplete="off"
            value={value.name ?? ''}
            error={errors?.name}
            onChange={(e) => onChange({ ...value, name: e.target.value })}
          />
          <TextField
            id={`${id}-mobile`}
            label={t('households.picker.mobile')}
            inputMode="tel"
            autoComplete="off"
            value={value.mobile ?? ''}
            error={errors?.mobile}
            onChange={(e) => onChange({ ...value, mobile: e.target.value })}
          />
          <EmailAddressField
            id={`${id}-email`}
            value={value.email ?? ''}
            error={errors?.email}
            onChange={(e) => onChange({ ...value, email: e.target.value })}
          />
        </div>
      )}
      {error && (
        <p id={`${id}-error`} role="alert" className="text-destructive text-sm">
          {error}
        </p>
      )}
    </fieldset>
  );
}
