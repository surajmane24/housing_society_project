/**
 * The only places that show what a person typed: a text node, so every character appears as it was typed. Nothing is run, nothing is formatted
 * and a web address is no link (F-008 C-4, F-009 AC-2.5). `noHtmlInNotices.test.ts` and `noHtmlInComplaints.test.ts` keep it that way.
 */
export function PlainText({ text, testId }: { text: string; testId?: string }) {
  return (
    <p className="[overflow-wrap:anywhere] whitespace-pre-wrap" data-testid={testId}>
      {text}
    </p>
  );
}

/** A text of one line (a title, a name, a place), inside another text. */
export function PlainLine({ text }: { text: string }) {
  return <span className="[overflow-wrap:anywhere]">{text}</span>;
}
