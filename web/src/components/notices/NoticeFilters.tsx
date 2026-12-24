'use client';

import { NOTICE_CATEGORIES } from '@hsp/shared/constants';
import { NOTICE_LIMITS, noticeSearch } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { SearchFilter, SelectFilter } from '@/components/list/FilterBar';

/** The search of the feed, of all notices and of the read receipts: it says when the text cannot be searched for (AC-7.2, 8.2). */
export function NoticeSearchFilter({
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
        id="notices-search"
        label={t('notices.list.search')}
        placeholder={placeholder}
        // the server counts characters; an emoji is two units of `maxLength`
        maxLength={NOTICE_LIMITS.searchMax * 2}
        value={value}
        onChange={onChange}
      />
      {noticeSearch(value) === null && (
        <p role="status" className="text-muted-foreground mt-1.5 text-sm">
          {t('notices.list.searchHint')}
        </p>
      )}
    </div>
  );
}

export function NoticeCategoryFilter({ value, onChange }: { value: string; onChange: (category: string) => void }) {
  const { t } = useTranslation();
  return (
    <SelectFilter
      id="notices-category"
      label={t('notices.fields.category')}
      value={value}
      options={NOTICE_CATEGORIES.map((c) => ({ value: c, label: t(`noticeCategory.${c}`) }))}
      onChange={onChange}
    />
  );
}
