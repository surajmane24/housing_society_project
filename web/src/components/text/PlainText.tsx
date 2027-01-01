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

/** A text of our own with dates in it, such as a period: a line never ends inside a date ("01-Dec-2026"). */
export function WholeDates({ text }: { text: string }) {
  return text.split(/(\d{2}-[A-Za-z]{3}-\d{4})/).map((part, i) =>
    i % 2 === 1 ? (
      <span key={i} className="whitespace-nowrap">
        {part}
      </span>
    ) : (
      part
    ),
  );
}

/** A text of one line (a title, a name, a place), inside another text. */
export function PlainLine({ text }: { text: string }) {
  return <span className="[overflow-wrap:anywhere]">{text}</span>;
}
