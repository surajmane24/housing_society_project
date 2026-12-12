'use client';

import { LANGUAGES } from '@hsp/shared/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';

/** The language choice (English, Hindi, Marathi) from the one shared list. */
export function LanguageSelect({
  id,
  value,
  onChange,
  label,
}: {
  id?: string;
  value: string;
  onChange: (code: string) => void;
  label: string;
}) {
  return (
    <Select value={value} onValueChange={onChange}>
      <SelectTrigger id={id} aria-label={label} className="w-full sm:w-48">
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
  );
}
