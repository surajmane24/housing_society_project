import { NOTICE_CATEGORIES } from '@hsp/shared/constants';
import { NOTICE_LIMITS, noticeSearch } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { colors } from '@/theme';

/** The search of the feed and of all notices: it says when the text cannot be searched for (AC-7.2, 8.2). */
export function NoticeSearchFilter({ value, onChange }: { value: string; onChange: (text: string) => void }) {
  const { t } = useTranslation();
  return (
    <>
      <SearchFilter
        label={t('notices.list.search')}
        placeholder={t('notices.list.searchPlaceholder')}
        // the server counts characters; an emoji is two units of `maxLength`
        maxLength={NOTICE_LIMITS.searchMax * 2}
        value={value}
        onChange={onChange}
      />
      {noticeSearch(value) === null ? (
        <Text style={styles.hint} testID="search-hint">
          {t('notices.list.searchHint')}
        </Text>
      ) : null}
    </>
  );
}

export function NoticeCategoryFilter({ value, onChange }: { value: string; onChange: (category: string) => void }) {
  const { t } = useTranslation();
  return (
    <ChoiceFilter
      testID="filter-category"
      label={t('notices.fields.category')}
      allLabel={t('common.all')}
      value={value}
      options={NOTICE_CATEGORIES.map((c) => ({ value: c, label: t(`noticeCategory.${c}`) }))}
      onChange={onChange}
    />
  );
}

const styles = StyleSheet.create({ hint: { color: colors.muted, fontSize: 14 } });
