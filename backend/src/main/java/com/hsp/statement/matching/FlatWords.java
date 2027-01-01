package com.hsp.statement.matching;

import com.hsp.statement.matching.MatchFacts.FlatFacts;
import com.hsp.statement.reading.StatementWords;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Labels, numbers or names of flats, to find them as whole words in a bank text. The time depends on the length of the text, not on the number of flats. */
final class FlatWords {

    private static final Pattern DAY_AND_MONTH = Pattern.compile("(?:0?[1-9]|[12][0-9]|3[01])/(?:0?[1-9]|1[0-2])");

    private final Map<String, List<FlatFacts>> flats = new HashMap<>();
    private final Set<String> firstWords = new HashSet<>();
    private int longest;

    private record Found(int start, int end, List<FlatFacts> flats) {}

    void add(String text, FlatFacts flat) {
        String key = text.toLowerCase(Locale.ROOT);
        flats.computeIfAbsent(key, k -> new ArrayList<>()).add(flat);
        firstWords.add(key.substring(0, endOfWord(key, 0)));
        longest = Math.max(longest, key.length());
    }

    private static final Pattern AND = Pattern.compile("\\s*(?:[&+,]\\s*|(?<=\\s)and\\s+)");

    /** What is a part of something longer does not count: of {@code 12/B} only flat {@code 12/B}, if there is also a flat {@code 12}. */
    List<FlatFacts> in(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return flats(find(t, f -> true));
    }

    /**
     * The same for whole labels. A label with more digits behind it ({@code A-302/303}, {@code B-302-1}) or before it ({@code 5-1-302}) may be another flat, perhaps one that
     * is deleted (E-10); the same with one letter alone behind it ({@code A-101-B}). {@code 1/12} is a day more often than flat 12 of wing 1. And {@code SUNIL B 302} is a
     * payer with an initial. Such a text still suggests by the number.
     */
    List<FlatFacts> standingAloneIn(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return flats(standingAlone(t));
    }

    /**
     * The flats of the numbers that are added to a label with {@code &}, {@code +}, a comma or "and", behind it (X-3) or in front of it (Y-3): {@code A-101 & 102} and
     * {@code 101 & A-102} are money for two flats. A number of no flat is passed over; the number of another label is none.
     */
    List<FlatFacts> addedTo(String text, FlatWords numbers) {
        String t = text.toLowerCase(Locale.ROOT);
        List<FlatFacts> added = new ArrayList<>();
        List<Found> labels = standingAlone(t);
        for (Found label : labels) {
            Matcher and = AND.matcher(t).useTransparentBounds(true).region(label.end(), t.length());
            while (and.lookingAt() && isWordChar(t, and.end())) {
                int start = and.end();
                int end = numbers.longestAt(t, start);
                if (end > 0) {
                    added.addAll(numbers.flats.get(t.substring(start, end)));
                }
                and.region(Math.max(end, endOfWord(t, start)), t.length());
            }
        }
        if (labels.stream().anyMatch(l -> endBeforeAnd(t, l.start()) > 0)) {
            added.addAll(inFrontOf(labels, t, numbers));
        }
        return added;
    }

    private List<FlatFacts> inFrontOf(List<Found> labels, String t, FlatWords numbers) {
        List<Found> anyLabel = find(t, f -> true);
        List<Found> allNumbers = numbers.find(t, f -> true);
        List<FlatFacts> added = new ArrayList<>();
        for (Found label : labels) {
            int end = endBeforeAnd(t, label.start());
            while (end > 0 && !isIn(anyLabel, end)) {
                int last = end;
                Found number = allNumbers.stream().filter(n -> n.end() == last).findFirst().orElse(null);
                int start = number == null ? beginOfWord(t, end) : number.start();
                if (number != null) {
                    added.addAll(number.flats());
                } else if (!isDigit(t, start)) {
                    break; // a word: what stands in front of it is said about something else
                }
                end = endBeforeAnd(t, start);
            }
        }
        return added;
    }

    private static boolean isIn(List<Found> labels, int end) {
        return labels.stream().anyMatch(l -> l.start() < end && l.end() >= end);
    }

    /** The end of the word in front of {@code &}, {@code +}, a comma or "and" that stands directly before {@code start}, or -1. */
    private static int endBeforeAnd(String t, int start) {
        int end = skipBack(t, start, "");
        if (end > 0 && "&+,".indexOf(t.charAt(end - 1)) >= 0) {
            end = skipBack(t, end - 1, "");
        } else if (end < start && end > 3 && t.startsWith("and", end - 3) && Character.isWhitespace(t.charAt(end - 4))) {
            end = skipBack(t, end - 3, "");
        } else {
            return -1;
        }
        return isWordChar(t, end - 1) ? end : -1;
    }

    private static int skipBack(String t, int end, String also) {
        int i = end;
        while (i > 0 && (Character.isWhitespace(t.charAt(i - 1)) || also.indexOf(t.charAt(i - 1)) >= 0)) {
            i--;
        }
        return i;
    }

    private List<Found> standingAlone(String t) {
        return find(t, f -> isWhole(t, f) && !isDoubtful(t, f));
    }

    private static boolean isWhole(String t, Found f) {
        return !(isSign(t, f.end()) && isDigit(t, f.end() + 1)) && !(isDigit(t, f.start()) && isSign(t, f.start() - 1) && isDigit(t, f.start() - 2))
                && !DAY_AND_MONTH.matcher(t.substring(f.start(), f.end())).matches();
    }

    /** One letter alone behind the label (X-4), not the begin of a second label as in {@code A-101/A-102}; or an initial before the number (X-1). */
    private boolean isDoubtful(String t, Found f) {
        return isSign(t, f.end()) && isOneLetter(t, f.end() + 1) && longestAt(t, f.end() + 1) < 0 || isInitial(t, f.start());
    }

    /** Labels that are no sure sign because they are doubtful. Beside a sure sign for another flat they still make the line ask: two flats are named. */
    List<FlatFacts> doubtfulIn(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return flats(find(t, f -> isWhole(t, f)).stream().filter(f -> isDoubtful(t, f)).toList());
    }

    /** The end of the longest entry that begins here and is a whole word ({@code 12/B} before {@code 12}), or -1. */
    private int longestAt(String t, int start) {
        int longestEnd = -1;
        for (int end = endOfWord(t, start); end <= Math.min(t.length(), start + longest); end++) {
            if (!isWordChar(t, end) && isWordChar(t, end - 1) && flats.containsKey(t.substring(start, end))) {
                longestEnd = end;
            }
        }
        return longestEnd;
    }

    private static List<FlatFacts> flats(List<Found> found) {
        return found.stream().map(Found::flats).flatMap(Collection::stream).distinct().toList();
    }

    /**
     * One letter and a space, behind a word that does not announce a flat (X-1). A dot between the two is how an initial is written, so it counts like a space (Y-2); behind a
     * short form stands an account or a person (Y-1).
     */
    private static boolean isInitial(String t, int start) {
        if (!isOneLetter(t, start) || start + 1 >= t.length() || !Character.isWhitespace(t.charAt(start + 1))) {
            return false;
        }
        int end = skipBack(t, start, ".");
        if (end > 0 && t.charAt(end - 1) == LineTexts.SHORT_FORM_GONE) {
            return true;
        }
        int begin = beginOfWord(t, end);
        return begin < end && !StatementWords.ALL.beforeLabel().contains(t.substring(begin, end).toUpperCase(Locale.ROOT));
    }

    private static boolean isOneLetter(String t, int i) {
        return i < t.length() && Character.isLetter(t.charAt(i)) && !isWordChar(t, i + 1);
    }

    private List<Found> find(String t, Predicate<Found> counts) {
        List<Found> found = new ArrayList<>();
        for (int start = 0; start < t.length(); start++) {
            if (!isWordChar(t, start)) {
                continue;
            }
            int end = endOfWord(t, start);
            int next = end;
            if (firstWords.contains(t.substring(start, end))) {
                while (end <= start + longest) {
                    List<FlatFacts> here = flats.get(t.substring(start, end));
                    Found f = new Found(start, end, here);
                    if (here != null && counts.test(f)) {
                        found.add(f);
                    }
                    do {
                        end++;
                    } while (end <= t.length() && !(isWordChar(t, end - 1) && !isWordChar(t, end)));
                    if (end > t.length()) {
                        break;
                    }
                }
            }
            start = next;
        }
        return found.stream().filter(f -> found.stream().noneMatch(o -> o.start() <= f.start() && o.end() >= f.end() && o.end() - o.start() > f.end() - f.start())).toList();
    }

    private static int endOfWord(String t, int start) {
        int end = start;
        while (isWordChar(t, end)) {
            end++;
        }
        return end;
    }

    private static int beginOfWord(String t, int end) {
        int begin = end;
        while (isWordChar(t, begin - 1)) {
            begin--;
        }
        return begin;
    }

    private static boolean isSign(String t, int i) {
        return i >= 0 && i < t.length() && (t.charAt(i) == '-' || t.charAt(i) == '/');
    }

    private static boolean isDigit(String t, int i) {
        return i >= 0 && i < t.length() && t.charAt(i) >= '0' && t.charAt(i) <= '9';
    }

    /** Letters, digits and the signs of Devanagari, the same as in {@link LineTexts}. */
    private static boolean isWordChar(String t, int i) {
        if (i < 0 || i >= t.length()) {
            return false;
        }
        int type = Character.getType(t.charAt(i));
        return Character.isLetterOrDigit(t.charAt(i)) || type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.SURROGATE;
    }
}
