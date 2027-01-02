package com.hsp.statement.matching;

import com.hsp.statement.matching.FlatWords.Found;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.reading.StatementWords;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Whether a bank text names one flat for sure (F-012.1 design 16.4 to 16.6, A-13). The rule is turned round: not a list of what must ask, but of what may stand there. A label is a
 * sure sign only when it stands whole ({@link #isWhole}), and the line is sure only when HSP can say of every other piece of the text what it is ({@link #isUnclear}). <b>Every
 * condition only takes sureness away;</b> to allow more, a word goes into {@code statement-words.json} or a line into a method that says what it allows.
 */
final class SureSigns {

    private static final String BEFORE = "/-,:;([#=>*\"";
    private static final String BEHIND = "/-,.:;)]<*\"&+";
    /** Between a label and the word in front of it. The dot is none of them: {@code M. B 302} is a name. */
    private static final String BETWEEN = "/-,:;([#=>";
    private static final Pattern DAY_AND_MONTH = Pattern.compile("(?:0?[1-9]|[12][0-9]|3[01])/(?:0?[1-9]|1[0-2])");
    private static final Pattern SHORT_NUMBER = Pattern.compile("[0-9]{1,2}");
    /** {@code D101}, {@code X2}, {@code 101B}. */
    private static final Pattern LIKE_A_LABEL = Pattern.compile("\\p{L}{1,2}[0-9]{1,4}\\p{L}?|[0-9]{1,4}\\p{L}");
    /** The end of what stands before the number of an account. */
    private static final Pattern BEHIND_SHORT_FORM = Pattern.compile(LineTexts.SHORT_FORM_GONE + "\\s{0,3}(?:no\\.?|:)?\\s{0,3}$");
    private static final int SHORT_FORM_REACH = 12;
    private static final Set<String> MONTHS = Set.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec", "january", "february", "march", "april", "june", "july", "august",
            "september", "october", "november", "december");
    private static final Set<String> LABEL_WORDS = small(StatementWords.ALL.labelWords());
    private static final Set<String> FLAT_WORDS = small(StatementWords.ALL.flatWords());
    private static final Set<String> WING_WORDS = small(StatementWords.ALL.wingWords());
    private static final Set<String> COUNT_WORDS = small(StatementWords.ALL.countWords());
    private static final Set<String> JOIN_WORDS = small(StatementWords.ALL.joinWords());
    private static final Set<String> MONEY_BACK = small(StatementWords.ALL.moneyBack());
    private static final Set<String> BANK_WORDS = small(StatementWords.ALL.noPayerName());

    private final MatchFacts facts;
    /** The text as {@link LineTexts} leaves it, in small letters. */
    private final String t;
    /** Places where a label stands, whole or not. */
    private final List<Found> labels;
    private final Set<Integer> labelStarts;
    /** The text without what belongs to the flat that is named: the same length, so a place is the same in both. */
    private String rest;
    private boolean unknownBill;
    private final Map<UUID, Set<Sign>> signs = new HashMap<>();
    private boolean sure;

    /** @param payer the flat of a remembered UPI ID that is a sure sign, or null */
    SureSigns(String words, UUID payer, MatchFacts facts) {
        this.facts = facts;
        this.t = words.toLowerCase(Locale.ROOT);
        StringBuilder withoutBills = new StringBuilder(t);
        Matcher bills = LineTexts.BILL.matcher(t);
        while (bills.find()) {
            UUID flat = facts.flatOfLiveBill(bills.group(1) + "/" + bills.group(2));
            if (flat != null && facts.flat(flat) != null) {
                add(flat, Sign.BILL_NUMBER);
            } else {
                unknownBill = true;
            }
            clear(withoutBills, bills.start(), bills.end());
        }
        this.labels = facts.labels().find(withoutBills.toString());
        this.labelStarts = labels.stream().map(Found::start).collect(Collectors.toSet());
        for (Found label : labels) {
            label.flats().stream().filter(f -> isWhole(label, f)).forEach(f -> add(f.id(), Sign.FLAT_LABEL));
        }
        boolean byText = !signs.isEmpty();
        if (payer != null) {
            add(payer, Sign.REMEMBERED_UPI);
        }
        if (!signs.isEmpty()) {
            lookAtTheRest(withoutBills, byText, payer);
        }
    }

    /** Every flat that is named for sure; when there is one, also those the text may mean, and why it is not clear. Empty without a sure sign. */
    Map<UUID, Set<Sign>> signs() {
        return signs;
    }

    /** One flat is named and nothing speaks against it. */
    boolean isSure() {
        return sure;
    }

    private void lookAtTheRest(StringBuilder text, boolean byText, UUID payer) {
        Set<UUID> named = Set.copyOf(signs.keySet());
        labels.stream().filter(l -> named.stream().anyMatch(l::isOf)).forEach(l -> clear(text, l.start(), l.end()));
        rest = text.toString();
        labels.stream().flatMap(l -> l.flats().stream()).filter(f -> !named.contains(f.id())).forEach(f -> add(f.id(), Sign.FLAT_NUMBER));
        List<Found> numbers = facts.numbers().find(rest);
        // a payer who is known writes the number of his flat without the wing
        numbers.stream().filter(n -> byText || !n.isOf(payer)).flatMap(n -> n.flats().stream()).filter(f -> !named.contains(f.id())).forEach(f -> add(f.id(), Sign.FLAT_NUMBER));
        boolean alone = signs.size() == 1;
        boolean unclear = false;
        if (named.size() == 1) {
            FlatFacts flat = facts.flat(named.iterator().next());
            unclear = namesAnotherWing(flat) || payer == null && isUnclear(flat, numbers);
            if (unclear) {
                add(flat.id(), Sign.TEXT_NOT_CLEAR);
            }
        }
        boolean moneyBack = anyWord(t, (start, end) -> MONEY_BACK.contains(t.substring(start, end)));
        if (moneyBack) {
            named.forEach(f -> add(f, Sign.MONEY_BACK));
        }
        sure = alone && !unclear && !moneyBack;
    }

    private void add(UUID flat, Sign sign) {
        signs.computeIfAbsent(flat, k -> EnumSet.noneOf(Sign.class)).add(sign);
    }

    // ---------------------------------------------------------------------------------------------- check 1: the label is whole (16.4)

    private boolean isWhole(Found label, FlatFacts flat) {
        return !DAY_AND_MONTH.matcher(t.substring(label.start(), label.end())).matches() && touchesNothing(label) && nothingHangsOn(label) && fitsTheWordInFront(label, flat) && fitsTheWordBehind(label, flat)
                && !isBeforeUpiId(label.end());
    }

    /** W-2. W-9 too: {@link LineTexts#CUT} is on neither list. */
    private boolean touchesNothing(Found label) {
        int before = label.start() - 1;
        int behind = label.end();
        boolean front = before < 0 || isSpaceOrGone(before) || BEFORE.indexOf(t.charAt(before)) >= 0
                || t.charAt(before) == '.' && LABEL_WORDS.contains(t.substring(FlatWords.beginOfWord(t, before), before));
        return front && (behind >= t.length() || isSpaceOrGone(behind) || BEHIND.indexOf(t.charAt(behind)) >= 0 && !(t.charAt(behind) == '.' && isWordChar(behind + 1)));
    }

    /** W-3: {@code A-101/102}, {@code 5-1-302}, {@code A-101-B}, {@code B-A-101}, {@code A-101 B}. */
    private boolean nothingHangsOn(Found label) {
        int start = label.start();
        int end = label.end();
        if (isHyphenOrSlash(end) && (isDigit(end + 1) || isOneLetter(end + 1) && !labelStarts.contains(end + 1))) {
            return false;
        }
        if (isHyphenOrSlash(start - 1)) {
            if (isDigit(start) && isDigit(start - 2)) {
                return false;
            }
            int word = FlatWords.beginOfWord(t, start - 1);
            if (word < start - 1 && (isOneLetter(word) || isNumber(t, word, start - 1))) {
                return false;
            }
        }
        return !hasWingBehind(end);
    }

    /** W-3 (e): the next word is the letter of a wing, {@code A-101 B}. */
    private boolean hasWingBehind(int end) {
        int next = overSpaces(t, end);
        return next > end && isOneLetter(next) && !labelStarts.contains(next) && facts.isWing(t.substring(next, next + 1));
    }

    /** W-4, W-7: {@code SUNIL B 302} is a payer with an initial, {@code SECTOR C-12} an address, {@code PAID ON 1-12} a day. */
    private boolean fitsTheWordInFront(Found label, FlatFacts flat) {
        String wing = small(flat.wing());
        boolean numbers = isNumber(wing, 0, wing.length()) && isNumber(flat.number(), 0, flat.number().length());
        if (numbers && !(flat.number().length() >= 3 && !isYear(flat.number())) && !isBehindFlatWord(label.start())) {
            return false;
        }
        boolean spaceForm = wing.length() == 1 && Character.isLetter(wing.charAt(0)) && Character.isWhitespace(t.charAt(label.start() + 1));
        if (!spaceForm && !SHORT_NUMBER.matcher(flat.number()).matches()) {
            return true;
        }
        int i = label.start();
        boolean sign = false;
        boolean dot = false;
        while (i > 0 && (isSpace(i - 1) || t.charAt(i - 1) == '.' || BETWEEN.indexOf(t.charAt(i - 1)) >= 0)) {
            i--;
            dot |= t.charAt(i) == '.';
            sign |= BETWEEN.indexOf(t.charAt(i)) >= 0;
        }
        if (i == 0) {
            return true;
        }
        if (!isWordChar(i - 1)) {
            return isSpaceOrGone(i - 1) && t.charAt(i - 1) != LineTexts.SHORT_FORM_GONE;
        }
        int word = FlatWords.beginOfWord(t, i);
        return LABEL_WORDS.contains(t.substring(word, i)) || !isOneLetter(word) && sign && !dot;
    }

    private boolean isBehindFlatWord(int start) {
        int end = back(start, ".:/-#");
        int word = FlatWords.beginOfWord(t, end);
        if (Set.of("no", "number").contains(t.substring(word, end))) {
            end = back(word, ".:/-#");
            word = FlatWords.beginOfWord(t, end);
        }
        return FLAT_WORDS.contains(t.substring(word, end));
    }

    /** W-5, W-6: {@code A-1 TRADERS}, {@code SHOP 5 MONTHS}. */
    private boolean fitsTheWordBehind(Found label, FlatFacts flat) {
        int next = overSpaces(t, label.end());
        if (!isWordChar(next)) {
            return true;
        }
        String word = t.substring(next, FlatWords.endOfWord(t, next));
        if (COUNT_WORDS.contains(word)) {
            return false;
        }
        return !SHORT_NUMBER.matcher(flat.number()).matches() || LABEL_WORDS.contains(word) || isYear(word) || labels.stream().anyMatch(l -> l.start() == next && l.isOf(flat.id()));
    }

    /** W-8: {@code b302 meena@bank} is a cut UPI ID. */
    private boolean isBeforeUpiId(int end) {
        int i = end;
        while (i < t.length() && (isSpace(i) || "._-".indexOf(t.charAt(i)) >= 0)) {
            i++;
        }
        return i < t.length() && t.charAt(i) == LineTexts.UPI_ID_GONE;
    }

    // --------------------------------------------------------------------------------------------- check 2: the text is explained (16.5)

    /** O-3: {@code B WING} beside A-101, {@code TOWER 2} beside 1-101; or the letter of W-3 (e) behind a label of the flat. */
    private boolean namesAnotherWing(FlatFacts flat) {
        return anyWord(rest, (start, end) -> WING_WORDS.contains(rest.substring(start, end)) && (isAnotherWing(wordBefore(start), flat) || isAnotherWing(wordBehind(end), flat)))
                || labels.stream().anyMatch(l -> l.isOf(flat.id()) && hasWingBehind(l.end()));
    }

    private static boolean isAnotherWing(String word, FlatFacts flat) {
        return !word.isEmpty() && (word.length() == 1 && Character.isLetter(word.charAt(0)) || isNumber(word, 0, word.length())) && !word.equals(small(flat.wing()));
    }

    /** The word before, with spaces or one dot between; else empty. */
    private String wordBefore(int start) {
        int end = start;
        boolean dot = false;
        while (end > 0 && (isSpace(end - 1) || !dot && rest.charAt(end - 1) == '.')) {
            end--;
            dot |= rest.charAt(end) == '.';
        }
        return end == start ? "" : rest.substring(FlatWords.beginOfWord(rest, end), end);
    }

    private String wordBehind(int end) {
        int start = end;
        boolean dot = false;
        while (start < rest.length() && (isSpace(start) || !dot && rest.charAt(start) == '.')) {
            dot |= rest.charAt(start) == '.';
            start++;
        }
        return start == end ? "" : rest.substring(start, FlatWords.endOfWord(rest, start));
    }

    /** U: the text holds a piece that HSP cannot place. Names are plain words, and HSP does not know names, so a plain word is never one. */
    private boolean isUnclear(FlatFacts flat, List<Found> numbers) {
        return unknownBill || t.indexOf('@') >= 0 || anyWord(rest, (start, end) -> numbers.stream().noneMatch(n -> n.start() <= start && n.end() >= end) && !isExplained(start, end, flat));
    }

    private boolean isExplained(int start, int end, FlatFacts flat) {
        String word = rest.substring(start, end);
        if (isNumber(word, 0, word.length())) {
            return !isJoined(start) && isKnownNumber(word, start, end, flat);
        }
        if (word.chars().anyMatch(c -> Character.isDigit(c) && (c < '0' || c > '9'))) {
            return false;
        }
        if (isOneLetter(start)) {
            return JOIN_WORDS.contains(word) || !isJoined(start);
        }
        return !LIKE_A_LABEL.matcher(word).matches() || BANK_WORDS.contains(word);
    }

    /** U-3, the whole list of numbers that are allowed beside a sure sign. */
    private boolean isKnownNumber(String n, int start, int end, FlatFacts flat) {
        if (n.chars().allMatch(c -> c == '0') || isYear(n) || n.length() >= 5 && !facts.isLastPartOfAnotherBill(n, flat.id())) {
            return true;
        }
        boolean afterYear = n.length() == 2 && start > 4 && rest.charAt(start - 1) == '-' && isYear(rest.substring(FlatWords.beginOfWord(rest, start - 1), start - 1)); // 2026-27
        boolean dayOrYear = n.length() <= 2 && (MONTHS.contains(wordAcross(start, -1)) || MONTHS.contains(wordAcross(end, 1)));
        boolean account = BEHIND_SHORT_FORM.matcher(rest.substring(Math.max(0, start - SHORT_FORM_REACH), start)).find();
        return afterYear || dayOrYear || account || n.equals(small(flat.wing())) && (WING_WORDS.contains(wordBefore(start)) || WING_WORDS.contains(wordBehind(end)));
    }

    /** The word beside a number, with one or two of blank, {@code -}, {@code /}, {@code .} and {@code '} between; else empty. */
    private String wordAcross(int from, int step) {
        int i = step < 0 ? from - 1 : from;
        int signs = 0;
        while (signs < 2 && i >= 0 && i < rest.length() && " -/.'".indexOf(rest.charAt(i)) >= 0) {
            i += step;
            signs++;
        }
        return signs == 0 || !FlatWords.isWordChar(rest, i) ? "" : step < 0 ? rest.substring(FlatWords.beginOfWord(rest, i + 1), i + 1) : rest.substring(i, FlatWords.endOfWord(rest, i));
    }

    /** Directly behind {@code &}, {@code +} or a word such as "and": it belongs to the payment, whatever it is. */
    private boolean isJoined(int start) {
        int end = back(start, "");
        if (end > 0 && "&+".indexOf(rest.charAt(end - 1)) >= 0) {
            return true;
        }
        return end < start && JOIN_WORDS.contains(rest.substring(FlatWords.beginOfWord(rest, end), end));
    }

    // -------------------------------------------------------------------------------------------------------------------- characters

    private interface Words {
        boolean test(int start, int end);
    }

    private static boolean anyWord(String text, Words wanted) {
        for (int i = 0; i < text.length(); i++) {
            if (FlatWords.isWordChar(text, i)) {
                int end = FlatWords.endOfWord(text, i);
                if (wanted.test(i, end)) {
                    return true;
                }
                i = end;
            }
        }
        return false;
    }

    /** Back over spaces and these signs; the same in the text and in the rest. */
    private int back(int end, String also) {
        int i = end;
        while (i > 0 && (isSpace(i - 1) || also.indexOf(t.charAt(i - 1)) >= 0)) {
            i--;
        }
        return i;
    }

    private static int overSpaces(String text, int from) {
        int i = from;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static void clear(StringBuilder text, int start, int end) {
        for (int i = start; i < end; i++) {
            text.setCharAt(i, LineTexts.GONE.charAt(0));
        }
    }

    private boolean isSpace(int i) {
        return Character.isWhitespace(t.charAt(i));
    }

    private boolean isSpaceOrGone(int i) {
        char c = t.charAt(i);
        return Character.isWhitespace(c) || c == LineTexts.GONE.charAt(0) || c == LineTexts.UPI_ID_GONE || c == LineTexts.SHORT_FORM_GONE;
    }

    private boolean isWordChar(int i) {
        return FlatWords.isWordChar(t, i);
    }

    private boolean isHyphenOrSlash(int i) {
        return i >= 0 && i < t.length() && (t.charAt(i) == '-' || t.charAt(i) == '/');
    }

    private boolean isDigit(int i) {
        return i >= 0 && i < t.length() && isAsciiDigit(t.charAt(i));
    }

    /** A word of one letter begins here. */
    private boolean isOneLetter(int i) {
        return i < t.length() && Character.isLetter(t.charAt(i)) && !isWordChar(i + 1) && !isWordChar(i - 1);
    }

    private static boolean isAsciiDigit(int c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isNumber(String text, int start, int end) {
        return start < end && text.substring(start, end).chars().allMatch(SureSigns::isAsciiDigit);
    }

    private static boolean isYear(String word) {
        return word.length() == 4 && isNumber(word, 0, 4) && word.compareTo("1990") >= 0 && word.compareTo("2099") <= 0;
    }

    private static String small(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    private static Set<String> small(List<String> words) {
        return words.stream().map(SureSigns::small).collect(Collectors.toUnmodifiableSet());
    }
}
