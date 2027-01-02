package com.hsp.statement.matching;

import com.hsp.statement.matching.FlatWords.Found;
import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.reading.StatementWords;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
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
    /** What is left of a removed piece, and the end of a cut text: nothing stands beside something else across them. */
    private static final String REMOVED = LineTexts.GONE + LineTexts.SHORT_FORM_GONE + LineTexts.UPI_ID_GONE + LineTexts.CUT;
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
    private static final Set<String> NUMBER_WORDS = Set.of("no", "number");
    /** A wing in letters of another script: {@code \u092c\u0940}. Longer words are names and words of a sentence. */
    private static final int LONGEST_FOREIGN_NAME = 3;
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
    /** What the wing words of the rest name. */
    private final List<WingName> wings = new ArrayList<>();
    /** Where these names stand. */
    private final Set<Integer> wingPlaces = new HashSet<>();
    /** O-4: a wing word stands there and the text does not say that it is the wing of the flat. */
    private boolean unexplainedWing;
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
        boolean otherLetter = false;
        for (Found n : numbers) {
            if (!byText && n.isOf(payer)) {
                otherLetter |= namesAnother(n, facts.flat(payer));
            } else {
                n.flats().stream().filter(f -> !named.contains(f.id())).forEach(f -> add(f.id(), Sign.FLAT_NUMBER));
            }
        }
        if (!byText) {
            FlatFacts own = facts.flat(payer);
            String number = small(own.number());
            facts.numbers().in(number).stream().filter(f -> !named.contains(f.id()) && holdsWord(number + small(f.wing()))).forEach(f -> add(f.id(), Sign.FLAT_NUMBER));
            otherLetter |= hasOtherLetterOn(number, own);
        }
        boolean alone = signs.size() == 1;
        boolean unclear = false;
        if (named.size() == 1) {
            FlatFacts flat = facts.flat(named.iterator().next());
            readWings(flat);
            unclear = otherLetter || unexplainedWing || namesAnotherWing(flat) || payer == null && isUnclear(flat, numbers);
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
        return !DAY_AND_MONTH.matcher(t.substring(label.start(), label.end())).matches() && touchesNothing(label) && nothingHangsOn(label, flat) && fitsTheWordInFront(label, flat) && fitsTheWordBehind(label, flat)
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
    private boolean nothingHangsOn(Found label, FlatFacts flat) {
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
        return !hasWingBehind(end, flat);
    }

    /** W-3 (e): the next word is the letter of a wing, {@code A-101 B}. Not when a wing word says that it is the wing of this flat: {@code B-302 B WING}. */
    private boolean hasWingBehind(int end, FlatFacts flat) {
        int next = overSpaces(t, end);
        if (next == end || !isOneLetter(next) || labelStarts.contains(next)) {
            return false;
        }
        String letter = t.substring(next, next + 1);
        int word = across(t, next + 1);
        boolean own = letter.equals(small(flat.wing())) && WING_WORDS.contains(t.substring(word, FlatWords.endOfWord(t, word)));
        return facts.isWing(letter) && !own;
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
        if (NUMBER_WORDS.contains(t.substring(word, end))) {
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

    /** The name of a wing that a wing word gives. @param start of the name in the rest; of the whole word when both are one word */
    private record WingName(String name, int start) {}

    /** O-3: {@code B-WING} beside A-101, {@code TOWER2} beside 1-101; or the letter of W-3 (e) behind a label of the flat. */
    private boolean namesAnotherWing(FlatFacts flat) {
        String own = small(flat.wing());
        return wings.stream().anyMatch(w -> !w.name().equals(own)) || labels.stream().anyMatch(l -> l.isOf(flat.id()) && hasWingBehind(l.end(), flat));
    }

    private void readWings(FlatFacts flat) {
        String wing = small(flat.wing());
        Set<Integer> ownLabels = labels.stream().filter(l -> l.isOf(flat.id()) && t.startsWith(wing, l.start()) && isWhole(l, flat)).map(Found::start).collect(Collectors.toSet());
        anyWord(rest, (start, end) -> {
            List<WingName> names = wingNames(start, end, flat);
            unexplainedWing |= WING_WORDS.contains(rest.substring(start, end)) && names.stream().noneMatch(n -> n.name().equals(wing)) && !ownLabels.contains(behindWingWord(end));
            wings.addAll(names);
            names.forEach(n -> wingPlaces.add(n.start()));
            return false;
        });
    }

    /** What one word names, when it is a wing word with a name on its left or right, or a wing word and a name in one: {@code BWING}, {@code TOWER2}. */
    private List<WingName> wingNames(int start, int end, FlatFacts flat) {
        String word = rest.substring(start, end);
        List<WingName> names = new ArrayList<>();
        if (!WING_WORDS.contains(word)) {
            for (String w : WING_WORDS) {
                String front = word.endsWith(w) ? word.substring(0, word.length() - w.length()) : "";
                String behind = word.startsWith(w) ? word.substring(w.length()) : "";
                if (facts.isWing(front) || isNumber(front, 0, front.length())) {
                    names.add(new WingName(front, start));
                }
                // no letter behind it: TOWERS and WINGS are plain words (L-6)
                if (isNumber(behind, 0, behind.length())) {
                    names.add(new WingName(behind, start));
                }
            }
            return names;
        }
        int left = backAcross(start);
        addWingName(names, FlatWords.beginOfWord(rest, left), left, flat);
        int right = behindWingWord(end);
        addWingName(names, right, FlatWords.endOfWord(rest, right), flat);
        // A WING 302: the own wing is named, so the number is the one of the flat
        if (names.stream().anyMatch(n -> n.name().equals(small(flat.wing())))) {
            names.removeIf(n -> n.name().equals(small(flat.number())) && !facts.isWing(n.name()));
        }
        return names;
    }

    /** Where the next word behind a wing word begins; one {@code NO} or {@code NUMBER} may stand between. */
    private int behindWingWord(int end) {
        int right = across(rest, end);
        int behind = FlatWords.endOfWord(rest, right);
        return NUMBER_WORDS.contains(rest.substring(right, behind)) ? across(rest, behind) : right;
    }

    /**
     * A word beside a wing word that is a name: a letter, a wing of the society, a number, or a short word in letters that HSP cannot compare ({@code \u092c\u0940}). The
     * number of another flat is none: it names that flat (O-2). The number of the flat itself is one ({@code C-5 TOWER 5} asks, design 18.5), except when the own wing stands on
     * the other side of the wing word ({@code A WING 302}, {@link #wingNames}).
     */
    private void addWingName(List<WingName> names, int start, int end, FlatFacts flat) {
        String word = rest.substring(start, end);
        boolean name = isNumber(word, 0, word.length()) ? facts.isWing(word) || word.equals(small(flat.number())) || facts.numbers().in(word).isEmpty()
                : facts.isWing(word) || isLetterOrForeign(word);
        if (name) {
            names.add(new WingName(word, start));
        }
    }

    private static boolean isLetterOrForeign(String word) {
        return word.length() == 1 && Character.isLetter(word.charAt(0)) || word.length() <= LONGEST_FOREIGN_NAME && word.chars().anyMatch(c -> Character.isLetter(c) && (c < 'a' || c > 'z'));
    }

    /** The one rule for "beside" (design 18.1): whatever is neither a letter nor a digit, but not across a removed piece. */
    private static boolean mayStandBetween(String text, int i) {
        // both halves of a sign that needs two characters
        int c = i > 0 && Character.isSurrogatePair(text.charAt(i - 1), text.charAt(i)) ? text.codePointAt(i - 1) : text.codePointAt(i);
        int type = Character.getType(c);
        return !Character.isLetterOrDigit(c) && type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK && REMOVED.indexOf(c) < 0;
    }

    private static int across(String text, int from) {
        int i = from;
        while (i < text.length() && mayStandBetween(text, i)) {
            i++;
        }
        return i;
    }

    private int backAcross(int end) {
        int i = end;
        while (i > 0 && mayStandBetween(rest, i - 1)) {
            i--;
        }
        return i;
    }

    /**
     * O-2: a payer who is known writes the number of his flat without the wing. With the wing of another flat beside it he means that one, which is suggested; with any other
     * letter HSP does not know what he means.
     *
     * @return such another letter stands there
     */
    private boolean namesAnother(Found number, FlatFacts own) {
        boolean letter = false;
        for (int step : new int[] {-1, 1}) {
            String word = neighbour(number, step, own);
            FlatFacts other = otherFlat(word, number.flats(), own);
            if (other != null) {
                add(other.id(), Sign.FLAT_NUMBER);
            } else {
                letter |= isLetterOrForeign(word) && !word.equals(small(own.wing()));
            }
        }
        return letter;
    }

    /** The nearest word on one side of the number, over the words that stand around a label ({@code 302 FLAT NO B}), or empty. A wing may be called {@code SHOP}: that one is not passed over. */
    private String neighbour(Found number, int step, FlatFacts own) {
        int start = number.start();
        int end = number.end();
        while (true) {
            if (step < 0) {
                end = backAcross(start);
                start = FlatWords.beginOfWord(rest, end);
            } else {
                start = across(rest, end);
                end = FlatWords.endOfWord(rest, start);
            }
            String word = rest.substring(start, end);
            if (!LABEL_WORDS.contains(word) || otherFlat(word, number.flats(), own) != null) {
                return word;
            }
        }
    }

    private static FlatFacts otherFlat(String wing, List<FlatFacts> flats, FlatFacts own) {
        return flats.stream().filter(f -> !f.id().equals(own.id()) && small(f.wing()).equals(wing)).findFirst().orElse(null);
    }

    /** {@code 302K}, {@code K302}: one letter and the number in one word, and it is not the wing of a flat with this number. */
    private boolean hasOtherLetterOn(String number, FlatFacts own) {
        List<FlatFacts> flats = facts.numbers().in(number);
        for (int i = rest.indexOf(number); i >= 0; i = rest.indexOf(number, i + 1)) {
            int end = i + number.length();
            boolean front = isLetterAt(i - 1) && !FlatWords.isWordChar(rest, i - 2) && !FlatWords.isWordChar(rest, end);
            boolean behind = isLetterAt(end) && !FlatWords.isWordChar(rest, end + 1) && !FlatWords.isWordChar(rest, i - 1);
            if (front || behind) {
                String letter = rest.substring(front ? i - 1 : end, front ? i : end + 1);
                if (flats.stream().noneMatch(f -> small(f.wing()).equals(letter)) && !letter.equals(small(own.wing()))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isLetterAt(int i) {
        return i >= 0 && i < rest.length() && Character.isLetter(rest.charAt(i));
    }

    /** {@code 302B}, as a whole word of the rest. */
    private boolean holdsWord(String word) {
        for (int i = rest.indexOf(word); i >= 0; i = rest.indexOf(word, i + 1)) {
            if (!FlatWords.isWordChar(rest, i - 1) && !FlatWords.isWordChar(rest, i + word.length())) {
                return true;
            }
        }
        return false;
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
        return afterYear || dayOrYear || account || n.equals(small(flat.wing())) && wingPlaces.contains(start);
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
