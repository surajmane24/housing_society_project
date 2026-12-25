'use client';

import { describeNoticeError, urgentLimitText, useMe, useNoticeAudience } from '@hsp/shared/api';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';

/**
 * The question before a notice is published (AC-4.1, 4.5), for the form and for the page of a draft. The number is asked for at this moment: the
 * people who get the message, so everybody but the publisher (Q21). When no Urgent notice is left the person reads until when, instead of the question
 * (AC-4.6); the server decides again.
 */
export function usePublishQuestion(onConfirm: (urgent: boolean) => void): {
  ask: (urgent: boolean) => Promise<void>;
  isAsking: boolean;
  /** Why there is no question, or null. */
  problem: string | null;
  forgetProblem: () => void;
  dialog: ReactNode;
} {
  const { t } = useTranslation();
  const client = useHspClient();
  const society = useMe(client).data?.society.name ?? '';
  const audience = useNoticeAudience(client);
  const [open, setOpen] = useState(false);
  const [question, setQuestion] = useState({ urgent: false, count: 0 });
  const [problem, setProblem] = useState<string | null>(null);

  const ask = async (urgent: boolean) => {
    setProblem(null);
    try {
      const now = await audience.mutateAsync();
      if (urgent && now.urgentLeft <= 0 && now.urgentNextAt) {
        setProblem(urgentLimitText(now.urgentNextAt, t));
        return;
      }
      setQuestion({ urgent, count: now.recipients });
      setOpen(true);
    } catch (error) {
      setProblem(describeNoticeError(error, t));
    }
  };

  const key = `${question.urgent ? 'urgentText' : 'text'}${question.count === 1 ? 'One' : ''}`;
  return {
    ask,
    isAsking: audience.isPending,
    problem,
    forgetProblem: () => setProblem(null),
    dialog: (
      <ConfirmDialog
        open={open}
        onOpenChange={setOpen}
        title={t('notices.publish.title')}
        description={`${t(`notices.publish.${key}`, { count: question.count, society })} ${t('notices.publish.once')}`}
        confirmLabel={t('notices.action.publish')}
        cancelLabel={t('notices.action.goBack')}
        onConfirm={() => onConfirm(question.urgent)}
      />
    ),
  };
}
