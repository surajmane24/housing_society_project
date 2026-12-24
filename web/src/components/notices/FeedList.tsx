'use client';

import type { NoticeFeedItem } from '@hsp/shared/api';
import { formatDate, noticeFileCounts } from '@hsp/shared/format';
import Link from 'next/link';
import type { ComponentType } from 'react';
import { useTranslation } from 'react-i18next';
import { Card, CardContent } from '@/components/ui/card';
import { NoticeMarks } from './NoticeBadges';
import { NoticeTitle } from './NoticeText';

/** One notice in the feed (AC-8.1): the start of the text stands in a text node, like the whole text on its page. */
function NoticeFeedCard({ item }: { item: NoticeFeedItem }) {
  const { t } = useTranslation();
  const facts = [
    t(`noticeCategory.${item.category}`),
    formatDate(item.publishedAt),
    ...noticeFileCounts(item.pictures, item.pdfs, t),
  ];
  return (
    <Card>
      <CardContent className="flex flex-col gap-2" data-testid="notice-card">
        <NoticeMarks notice={item} />
        <h2 className="text-lg font-semibold">
          <Link href={`/notices/${item.id}`} className="underline-offset-4 hover:underline">
            <NoticeTitle title={item.title} />
          </Link>
        </h2>
        <p className="text-muted-foreground text-sm">{facts.join(' · ')}</p>
        <p className="text-sm [overflow-wrap:anywhere]">{item.textStart}</p>
      </CardContent>
    </Card>
  );
}

/** What the feed can show, by the `type` of the item. F-011 adds its own type here (C-6). */
const CARDS: Record<string, ComponentType<{ item: NoticeFeedItem }> | undefined> = { NOTICE: NoticeFeedCard };

/** A type that this app does not know yet is left out. */
export function FeedList({ items }: { items: NoticeFeedItem[] }) {
  return (
    <ul className="flex flex-col gap-3">
      {items.map((item) => {
        const FeedCard = CARDS[item.type];
        return (
          FeedCard && (
            <li key={item.id}>
              <FeedCard item={item} />
            </li>
          )
        );
      })}
    </ul>
  );
}
