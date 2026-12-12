import { useLocalSearchParams } from 'expo-router';
import { PersonScreen } from '@/components/people/PersonScreen';

export default function Person() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return <PersonScreen id={String(id)} />;
}
