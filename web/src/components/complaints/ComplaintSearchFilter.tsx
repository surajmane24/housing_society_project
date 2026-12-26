'use client';

import { COMPLAINT_SEARCH_MAX, complaintSearch } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { SearchFilter } from '@/components/list/FilterBar';

/** The search of both lists: it says when the text cannot be searched for (AC-4.2, AC-6.3). */
export function ComplaintSearchFilter({
  placeholder,
  value,
  onChange,
}: {
  placeholder: string;
  value: string;
  onChange: (text: string) => void;
}) {
  const { t } = useTranslation();
  return (
    <div>
      <SearchFilter
        id="complaints-search"
        label={t('complaints.list.search')}
        placeholder={placeholder}
        // the server counts characters; an emoji is two units of `maxLength`
        maxLength={COMPLAINT_SEARCH_MAX * 2}
        value={value}
        onChange={onChange}
      />
      {complaintSearch(value) === null && (
        <p role="status" className="text-muted-foreground mt-1.5 text-sm">
          {t('complaints.list.searchHint')}
        </p>
      )}
    </div>
  );
}
