'use client';

import { useRaiserStep } from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { EntryForm } from './EntryForm';

/** Where the raiser writes to the committee (US-10), while the server lets him comment. */
export function CommentBox({ id, allowed }: { id: string; allowed: boolean }) {
  const { t } = useTranslation();
  const step = useRaiserStep(useHspClient(), id);
  const [sent, setSent] = useState(0);
  return (
    <div className="flex flex-col gap-3 empty:hidden" data-testid="comment-box">
      <EntryForm
        key={sent}
        id="comment-text"
        title={t('complaints.comment.title')}
        label={t('complaints.comment.text')}
        hint={t('complaints.comment.hint')}
        button={t('complaints.comment.send')}
        closed={!allowed}
        focus={sent > 0}
        onSend={async (entry) => {
          await step.mutateAsync({ step: 'comment', ...entry });
          setSent((n) => n + 1);
        }}
      />
      {sent > 0 && <FormAlert tone="info">{t('complaints.comment.sent')}</FormAlert>}
    </div>
  );
}
