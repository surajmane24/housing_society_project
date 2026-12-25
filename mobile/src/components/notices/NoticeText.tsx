import { PlainLine, PlainText } from '@/components/text/PlainText';

/** What a manager typed, shown by the one component for texts of people (F-008 C-4, AC-9.2). */
export function NoticeText({ text }: { text: string }) {
  return <PlainText text={text} testID="notice-text" />;
}

export function NoticeTitle({ title, large = false }: { title: string; large?: boolean }) {
  return <PlainLine text={title} large={large} testID="notice-title" />;
}
