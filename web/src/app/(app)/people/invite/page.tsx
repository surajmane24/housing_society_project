import { RequirePermission } from '@/components/layout/RequirePermission';
import { InviteScreen } from '@/components/people/InviteScreen';

/** S-6: invite a person. Only a Society Admin (PEOPLE_INVITE). */
export default function InvitePage() {
  return (
    <RequirePermission permission="PEOPLE_INVITE">
      <InviteScreen />
    </RequirePermission>
  );
}
