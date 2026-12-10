import { SafeAreaView } from 'react-native-safe-area-context';
import { StarterStatus } from '@/components/StarterStatus';

export default function Index() {
  return (
    <SafeAreaView style={{ flex: 1, justifyContent: 'center' }}>
      <StarterStatus />
    </SafeAreaView>
  );
}
