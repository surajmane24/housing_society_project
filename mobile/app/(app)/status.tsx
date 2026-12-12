import { SafeAreaView } from 'react-native-safe-area-context';
import { StarterStatus } from '@/components/StarterStatus';

/** S-9: the status screen of F-001 (needed for DC-1 and DC-2). It needs a login; the link is on "My profile". */
export default function Status() {
  return (
    <SafeAreaView style={{ flex: 1, justifyContent: 'center' }}>
      <StarterStatus />
    </SafeAreaView>
  );
}
