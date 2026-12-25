import { PlainLine, PlainText } from '@/components/text/PlainText';

/** What a manager typed, shown by the one component for texts of people (F-008 C-4, AC-9.2). */
export function NoticeText({ text }: { text: string }) {
  return <PlainText text={text} testId="notice-text" />;
}

export function NoticeTitle({ title }: { title: string }) {
  return <PlainLine text={title} />;
}
