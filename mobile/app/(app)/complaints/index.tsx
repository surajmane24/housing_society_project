import { useLocalSearchParams } from 'expo-router';
import { AllComplaintsScreen } from '@/components/complaints/AllComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** `pastTarget=true`: opened from the weekly summary (F-009 AC-13.11). */
export default function Screen() {
  const { pastTarget } = useLocalSearchParams<{ pastTarget?: string }>();
  return (
    <RequirePermission permission="COMPLAINTS_MANAGE">
      <AllComplaintsScreen key={String(pastTarget)} pastTarget={pastTarget === 'true'} />
    </RequirePermission>
  );
}
