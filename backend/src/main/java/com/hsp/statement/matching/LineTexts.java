package com.hsp.statement.matching;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.common.time.DayFirstDate;
import com.hsp.statement.entity.LineKind;
import com.hsp.statement.reading.StatementWords;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What is taken out of one bank text (design 5.3). What is removed leaves a {@code |}, so that the words beside it never become neighbours ({@code A <reference> 302} is not
 * the label {@code A 302}). A short form ({@code A/C}, {@code S/O}) leaves a {@code &brvbar;}: what stands behind it is an account or a person (Y-1). A whole UPI ID leaves
 * a {@code &Vert;}: what touches it in front may be a part of it (W-8).
 *
 * @param reference capitals and digits, 6 to 35 (F-005), or null: then a person types it (AC-6.4)
 * @param upiId in small letters, or null
 * @param payerName as it stands in the text, or null; never more than a hint
 * @param chequeNumbers every word of exactly 6 digits
 * @param paddedChequeNumber the last 6 digits of a reference cell that is otherwise zeros, or null. It only asks: a cheque number is never compared without its zeros (16.9)
 * @param words the text that is left for bill numbers, labels, flat numbers and names
 */
public record LineTexts(String reference, String upiId, String payerName, LineKind kind, PaymentMode mode, Set<String> chequeNumbers, String paddedChequeNumber, String words) {

    /** As many characters of a bank text are stored. */
    public static final int STORED = 500;

    static final String GONE = "|";
    static final char SHORT_FORM_GONE = '\u00a6';
    static final char UPI_ID_GONE = '\u2016';
    /** Stands at the end of a text that is as long as a stored one can be: what touches it may have been longer (W-9). */
    static final char CUT = '\u2026';
    /** No letter, sign of a letter or digit before, or behind: the borders of a whole word, also beside Devanagari. */
    static final String WORD_BEGIN = "(?<![\\p{L}\\p{M}\\p{N}])";
    static final String WORD_END = "(?![\\p{L}\\p{M}\\p{N}])";
    /** The number of a bill as F-004 writes it, also with {@code -} or a space before the last part. */
    static final Pattern BILL = Pattern.compile(WORD_BEGIN + "([0-9]{4}-[0-9]{2})[/ -]([0-9]{6})" + WORD_END);

    /** F-005. Without its zeros a reference is looked for only from this length on: a shorter rest stands inside other numbers too. */
    private static final int SHORTEST_REFERENCE = 6;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    private static final Pattern UPI_ID = Pattern.compile("(?<![A-Z0-9._-])[A-Z0-9._-]{1,60}@[A-Z]{2,30}" + WORD_END, Pattern.CASE_INSENSITIVE);
    private static final Pattern REFERENCE_WORD = Pattern.compile("[A-Z0-9]{12,22}", Pattern.CASE_INSENSITIVE);
    private static final Pattern WITH_COUNTRY_CODE = Pattern.compile("91[6-9][0-9]{9}");
    private static final Pattern PHONE = Pattern.compile("(?:\\+91[ -]?|" + WORD_BEGIN + "91[ -]|" + WORD_BEGIN + ")0?[6-9][0-9]{9}" + WORD_END);
    private static final Pattern IFSC = Pattern.compile(WORD_BEGIN + "[A-Z]{4}0[A-Z0-9]{6}" + WORD_END, Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_NUMBERS = Pattern.compile(WORD_BEGIN + "[0-9]{1,2}([/.-])[0-9]{1,2}\\1(?:[0-9]{4}|[0-9]{2})" + WORD_END);
    /** Not behind a letter and {@code -} or {@code /}: in {@code C-5 DEC 2026} the 5 belongs to the flat. */
    private static final Pattern DATE_NAME = Pattern.compile("(?<!\\p{L}[-/])" + WORD_BEGIN + "[0-9]{1,2}([/ -])[A-Z]{3,9}\\1(?:[0-9]{4}|[0-9]{2})" + WORD_END, Pattern.CASE_INSENSITIVE);
    /** Also with a digit directly behind it: {@code A/C101} is the account of {@code A/C 101} (Y-1). */
    private static final Pattern SHORT_FORM = Pattern.compile(WORD_BEGIN + "(?:" + String.join("|", StatementWords.ALL.shortForms().stream().map(Pattern::quote).toList()) + ")(?:" + WORD_END + "|(?=[0-9]))",
            Pattern.CASE_INSENSITIVE);
    /** {@code 6.337E+11}: what a spreadsheet leaves of a long number. The same for many rows. */
    private static final Pattern CUT_NUMBER = Pattern.compile("\\s*[0-9]+(?:[.,][0-9]+)?E[+-][0-9]{1,3}\\s*", Pattern.CASE_INSENSITIVE);
    /** {@code XXXXXXXX0302}: an account (AC-5.6). */
    private static final Pattern MASKED_NUMBER = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}*])[X*]{2,}+[0-9]++" + WORD_END, Pattern.CASE_INSENSITIVE);
    private static final Pattern PADDED_CHEQUE = Pattern.compile("0+([0-9]{6})");
    private static final Pattern SEVEN_DIGITS = Pattern.compile("[0-9]{7}");
    private static final Pattern PAYER = Pattern.compile("[\\p{L}\\p{M} .]{2,60}");

    /** @param referenceColumn the cell of the reference column, or the reference that was kept of this line; null without one */
    public static LineTexts of(String bankText, String referenceColumn) {
        String text = bankText == null ? "" : bankText.strip().replaceAll("\\s+", " ");
        Set<String> cheques = new LinkedHashSet<>();
        String withoutBills = BILL.matcher(text).replaceAll(GONE);
        words(withoutBills + " " + (referenceColumn == null ? "" : referenceColumn)).stream().filter(LineTexts::isSixDigits).forEach(cheques::add);
        List<String> all = words(text).stream().map(w -> w.toUpperCase(Locale.ROOT)).toList();
        LineKind kind = all.stream().map(LineTexts::kindOf).filter(Objects::nonNull).findFirst().orElse(LineKind.TRANSFER);
        PaymentMode mode = contains(all, StatementWords.ALL.upi()) ? PaymentMode.UPI : PaymentMode.BANK_TRANSFER;

        Matcher upi = UPI_ID.matcher(text);
        String upiId = upi.find() ? upi.group().toLowerCase(Locale.ROOT) : null;
        String withoutUpiId = UPI_ID.matcher(text).replaceAll(String.valueOf(UPI_ID_GONE)); // before the reference: digits inside a UPI ID are none
        String reference = clean(referenceColumn).or(() -> inText(withoutUpiId)).orElse(null);
        String left = withoutReference(withoutUpiId, reference);
        String bare = reference == null ? "" : reference.replaceFirst("^0+", "");
        left = bare.length() < SHORTEST_REFERENCE ? left : withoutReference(left, bare);
        left = PHONE.matcher(left).replaceAll(GONE);
        left = IFSC.matcher(left).replaceAll(GONE);
        left = MASKED_NUMBER.matcher(left).replaceAll(GONE);
        left = DATE_NUMBERS.matcher(left).replaceAll(GONE);
        left = DATE_NAME.matcher(left).replaceAll(m -> DayFirstDate.parse(m.group()).isPresent() ? "|" : Matcher.quoteReplacement(m.group()));
        left = SHORT_FORM.matcher(left).replaceAll(String.valueOf(SHORT_FORM_GONE));
        left = WORD.matcher(left).replaceAll(m -> SEVEN_DIGITS.matcher(m.group()).find() ? "|" : Matcher.quoteReplacement(m.group()));
        boolean cut = bankText != null && bankText.codePointCount(0, bankText.length()) >= STORED && !Character.isWhitespace(bankText.charAt(bankText.length() - 1));
        Matcher padded = PADDED_CHEQUE.matcher(referenceColumn == null ? "" : referenceColumn.strip());
        return new LineTexts(reference, upiId, payer(left), kind, mode, Set.copyOf(cheques), padded.matches() ? padded.group(1) : null, cut ? left + CUT : left);
    }

    /** The words of the bank stand before the words of the payer, so the first that says it is right (16.10): {@code UPI/.../CLEARING DUES} is no cheque. */
    private static LineKind kindOf(String word) {
        StatementWords w = StatementWords.ALL;
        return w.cheque().contains(word) ? LineKind.CHEQUE : w.cash().contains(word) ? LineKind.CASH : w.electronic().contains(word) ? LineKind.TRANSFER : null;
    }

    /** Letters and digits only. Empty for a length F-005 does not take, for a cell of zeros, which stands for "none", and for a number that a spreadsheet has cut. */
    private static Optional<String> clean(String cell) {
        String r = cell == null || CUT_NUMBER.matcher(cell).matches() ? "" : cell.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return r.length() < SHORTEST_REFERENCE || r.length() > 35 || r.chars().allMatch(c -> c == '0') ? Optional.empty() : Optional.of(r);
    }

    /** The first word that looks like a reference. A mobile number with its country code is none: it is the same each month, and a used reference is "Already recorded". */
    private static Optional<String> inText(String text) {
        return words(text).stream().filter(w -> REFERENCE_WORD.matcher(w).matches() && digits(w) >= 8 && !WITH_COUNTRY_CODE.matcher(w).matches()).findFirst().flatMap(LineTexts::clean);
    }

    /** Takes out every word the reference stands in, also when the text writes it with a sign between. */
    private static String withoutReference(String text, String reference) {
        if (reference == null) {
            return text;
        }
        StringBuilder p = new StringBuilder();
        for (char c : reference.toCharArray()) {
            p.append(p.isEmpty() ? "" : "[^\\p{L}\\p{N}]?").append(c);
        }
        Matcher m = Pattern.compile(p.toString(), Pattern.CASE_INSENSITIVE).matcher(text);
        StringBuilder out = new StringBuilder();
        int done = 0;
        while (m.find()) {
            int from = m.start();
            int to = m.end();
            while (from > done && Character.isLetterOrDigit(text.charAt(from - 1))) {
                from--;
            }
            while (to < text.length() && Character.isLetterOrDigit(text.charAt(to))) {
                to++;
            }
            if (from >= done) {
                out.append(text, done, from).append(GONE);
                done = to;
            }
        }
        return out.append(text.substring(Math.min(done, text.length()))).toString();
    }

    /** The first part between slashes that can be a name: letters, with a word that is not on the list of bank words. */
    private static String payer(String left) {
        if (left.indexOf('/') < 0) {
            return null;
        }
        for (String part : left.split("/")) {
            String p = part.strip();
            if (!PAYER.matcher(p).matches()) {
                continue;
            }
            List<String> words = words(p);
            boolean longEnough = words.size() >= 2 || words.size() == 1 && words.getFirst().length() >= 4;
            if (longEnough && words.stream().anyMatch(x -> x.length() > 1 && !StatementWords.ALL.noPayerName().contains(x.toUpperCase(Locale.ROOT)))) {
                return p;
            }
        }
        return null;
    }

    /** The bill numbers in the text, as F-004 writes them: {@code 2026-27/000123}. */
    public Set<String> billNumbers() {
        return BILL.matcher(words).results().map(m -> m.group(1) + "/" + m.group(2)).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Numbers that may be the last part of a second bill: {@code 000412} of {@code 2026-27/000411 AND 000412}. */
    public Set<String> billEndings() {
        return words(BILL.matcher(words).replaceAll(GONE)).stream().filter(LineTexts::isSixDigits).collect(Collectors.toSet());
    }

    private static boolean isSixDigits(String word) {
        return word.length() == 6 && digits(word) == 6;
    }

    private static List<String> words(String text) {
        return WORD.matcher(text).results().map(r -> r.group()).toList();
    }

    private static boolean contains(List<String> words, List<String> list) {
        return words.stream().anyMatch(list::contains);
    }

    private static long digits(String word) {
        return word.chars().filter(c -> c >= '0' && c <= '9').count();
    }

    /** Without the values (AC-11.5). */
    @Override
    public String toString() {
        return "LineTexts[" + kind + ", " + mode + "]";
    }
}
