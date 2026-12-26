'use client';

import { isComplaintsNotLinked, useMyComplaints, type ResidentComplaintItem } from '@hsp/shared/api';
import { complaintAbout, complaintNumber, complaintStatusText, formatDate } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { PlainLine } from '@/components/text/PlainText';
import { buttonVariants } from '@/components/ui/button';
import { ComplaintSearchFilter } from './ComplaintSearchFilter';
import { ComplaintsNotLinked } from './ComplaintParts';

/** `''` is "All"; the list opens with what is not closed (AC-4.2). */
const START = { search: '', show: 'NOT_CLOSED' };

/** S-55: the complaints the person raised and may see now (US-4), from the address of the raiser only. */
export function MyComplaintsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const list = useListState(START);
  const { search, show } = list.filters;
  const mine = useMyComplaints(client, { ...list.query, show: show || 'ALL' });
  // "You have not raised a complaint yet" must not be said to a person whose complaints are all closed
  const nothingOpen = mine.data?.items.length === 0 && show === 'NOT_CLOSED' && search.trim() === '';
  const any = useMyComplaints(client, { show: 'ALL', size: 1 }, nothingOpen);
  if (isComplaintsNotLinked(mine.error)) return <ComplaintsNotLinked />;
  return (
    <ListPage
      title={t('complaints.title')}
      action={
        <Link href="/my-complaints/new" className={buttonVariants()}>
          {t('complaints.raise')}
        </Link>
      }
      filters={
        <div className="grid gap-3 sm:grid-cols-[2fr_1fr]">
          <ComplaintSearchFilter
            placeholder={t('complaints.list.searchPlaceholder')}
            value={search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <SelectFilter
            id="complaints-show"
            label={t('complaints.list.show')}
            value={show}
            allLabel={t('complaints.shown.ALL')}
            options={(['NOT_CLOSED', 'CLOSED'] as const).map((s) => ({ value: s, label: t(`complaints.shown.${s}`) }))}
            onChange={(v) => list.setFilter('show', v)}
          />
        </div>
      }
      renderRows={(items) => <Rows items={items} />}
      data={mine.data}
      isPending={mine.isPending || (nothingOpen && any.isLoading)}
      isFetching={mine.isFetching}
      error={mine.error}
      onRetry={() => void mine.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={search.trim() !== '' || show === 'CLOSED'}
      onClearFilters={list.reset}
      emptyText={t(nothingOpen && any.data?.totalItems !== 0 ? 'complaints.list.noneOpen' : 'complaints.list.empty')}
      noMatchText={t('complaints.list.noMatch')}
      loadFailedText={t('complaints.list.loadFailed')}
    />
  );
}

function Rows({ items }: { items: ResidentComplaintItem[] }) {
  const { t } = useTranslation();
  return (
    <ul className="flex flex-col divide-y rounded-md border">
      {items.map((c) => (
        <li key={c.id} className="flex flex-col gap-1 p-3 [overflow-wrap:anywhere]" data-testid="complaint-row">
          <Link href={`/complaints/${c.id}`} className="font-medium underline-offset-4 hover:underline">
            {complaintNumber(c.number)}{' '}
            {c.title ? <PlainLine text={c.title} /> : <i>{t('complaints.list.titleRemoved')}</i>}
          </Link>
          <p className="text-sm">
            <span className="font-medium">{complaintStatusText(c, t)}</span>
            {' · '}
            {t(`complaintCategory.${c.category}`)}
            {' · '}
            {complaintAbout(c, t)}
          </p>
          <p className="text-muted-foreground text-sm">
            {`${t('complaints.fields.raisedAt')}: ${formatDate(c.raisedAt)} · ${t('complaints.fields.lastAt')}: ${formatDate(c.lastUpdateAt)}`}
          </p>
        </li>
      ))}
    </ul>
  );
}
