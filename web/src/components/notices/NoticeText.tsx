/**
 * The only two places that show what a manager typed: a text node, so every character appears as it was typed. Nothing is run, nothing is
 * formatted and a web address is no link (F-008 C-4, AC-9.2). `noHtmlInNotices.test.ts` keeps it that way.
 */
export function NoticeText({ text }: { text: string }) {
  return (
    <p className="[overflow-wrap:anywhere] whitespace-pre-wrap" data-testid="notice-text">
      {text}
    </p>
  );
}

export function NoticeTitle({ title }: { title: string }) {
  return <span className="[overflow-wrap:anywhere]">{title}</span>;
}
