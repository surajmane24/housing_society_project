'use client';

import { isRefused, useComplaint, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { HandlerView } from './HandlerView';
import { ComplaintNotLoaded, ResidentComplaint } from './ResidentComplaint';

/** S-57: one complaint. The permission only says which address is asked first; what is shown is what the server answers. */
export function ComplaintScreen({ id }: { id: string }) {
  const me = useMe(useHspClient()).data;
  if (!me) return null;
  const backTo = hasPermission(me.permissions, 'COMPLAINTS_OWN') ? '/my-complaints' : '/complaints';
  return hasPermission(me.permissions, 'COMPLAINTS_MANAGE') ? (
    <HandlerFirst id={id} backTo={backTo} />
  ) : (
    <ResidentComplaint id={id} backTo={backTo} />
  );
}

/** A handler who lost the role a moment ago still sees his own complaint, in the resident view (AC-5.9). */
function HandlerFirst({ id, backTo }: { id: string; backTo: string }) {
  const { t } = useTranslation();
  const query = useComplaint(useHspClient(), id);
  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (isRefused(query.error)) return <ResidentComplaint id={id} backTo={backTo} />;
  if (!query.data) return <ComplaintNotLoaded error={query.error} onRetry={() => void query.refetch()} />;
  return <HandlerView complaint={query.data} />;
}
