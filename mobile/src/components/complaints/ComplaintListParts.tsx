import type { ResidentComplaintItem } from '@hsp/shared/api';
import { complaintAbout, complaintNumber, complaintStatusText } from '@hsp/shared/format';
import { COMPLAINT_SEARCH_MAX, complaintSearch } from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text } from 'react-native';
import { SearchFilter } from '@/components/list/Filters';
import { PlainLine } from '@/components/text/PlainText';
import { colors } from '@/theme';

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
    <>
      <SearchFilter
        label={t('complaints.list.search')}
        placeholder={placeholder}
        // the server counts characters; an emoji is two units of `maxLength`
        maxLength={COMPLAINT_SEARCH_MAX * 2}
        value={value}
        onChange={onChange}
      />
      {complaintSearch(value) === null ? (
        <Text style={styles.muted} testID="search-hint">
          {t('complaints.list.searchHint')}
        </Text>
      ) : null}
    </>
  );
}

/** One complaint in a list: number, title, status, category and "About"; `children` for what each list says besides. A press opens it. */
export function ComplaintRow({
  complaint: c,
  children,
}: {
  complaint: Pick<
    ResidentComplaintItem,
    'id' | 'number' | 'title' | 'status' | 'closedHow' | 'category' | 'about' | 'flatLabel' | 'place'
  >;
  children: ReactNode;
}) {
  const { t } = useTranslation();
  const router = useRouter();
  return (
    <Pressable
      testID={`complaint-${c.id}`}
      accessibilityRole="link"
      onPress={() => router.push(`/complaints/${c.id}`)}
      style={styles.row}
    >
      <Text style={styles.muted}>{complaintNumber(c.number)}</Text>
      {c.title ? <PlainLine text={c.title} /> : <Text style={styles.gone}>{t('complaints.list.titleRemoved')}</Text>}
      <Text style={styles.status}>{complaintStatusText(c, t)}</Text>
      <Text style={styles.muted}>{`${t(`complaintCategory.${c.category}`)} · ${complaintAbout(c, t)}`}</Text>
      {children}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  status: { color: colors.text, fontSize: 14, fontWeight: '600' },
  muted: { color: colors.muted, fontSize: 14 },
  gone: { color: colors.muted, fontSize: 16, fontStyle: 'italic' },
});
