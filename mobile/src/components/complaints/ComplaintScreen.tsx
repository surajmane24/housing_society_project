import { isRefused, useComplaint, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { useHspClient } from '@/providers';
import { ComplaintLoading, ComplaintNotLoaded } from './ComplaintParts';
import { HandlerView } from './HandlerView';
import { ResidentComplaint } from './ResidentComplaint';

type BackTo = '/my-complaints' | '/complaints';

/** S-57 on the phone: one complaint. The permission only says which address is asked first; what is shown is what the server answers. */
export function ComplaintScreen({ id }: { id: string }) {
  const me = useMe(useHspClient()).data;
  if (!me) return <ComplaintLoading />;
  const backTo: BackTo = hasPermission(me.permissions, 'COMPLAINTS_OWN') ? '/my-complaints' : '/complaints';
  return hasPermission(me.permissions, 'COMPLAINTS_MANAGE') ? (
    <HandlerFirst id={id} backTo={backTo} />
  ) : (
    <ResidentComplaint id={id} backTo={backTo} />
  );
}

/** A handler who lost the role a moment ago still sees his own complaint, in the resident view (AC-5.9). */
function HandlerFirst({ id, backTo }: { id: string; backTo: BackTo }) {
  const query = useComplaint(useHspClient(), id);
  if (query.isPending) return <ComplaintLoading />;
  if (isRefused(query.error)) return <ResidentComplaint id={id} backTo={backTo} />;
  if (!query.data) return <ComplaintNotLoaded error={query.error} onRetry={() => void query.refetch()} />;
  return <HandlerView complaint={query.data} />;
}
