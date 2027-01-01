package com.hsp.statement.matching;

import com.hsp.statement.matching.MatchFacts.FlatFacts;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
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

    /** What is a part of something longer does not count: of {@code 12/B} only flat {@code 12/B}, if there is also a flat {@code 12}. */
    List<FlatFacts> in(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return find(t, f -> true);
    }

    /**
     * The same for whole labels. A label with more digits behind it ({@code A-302/303}, {@code B-302-1}) or before it ({@code 5-1-302}) may be another flat, perhaps one that
     * is deleted (E-10). And {@code 1/12} is a day more often than flat 12 of wing 1. Such a text still suggests by the number.
     */
    List<FlatFacts> standingAloneIn(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return find(t, f -> !(isSign(t, f.end()) && isDigit(t, f.end() + 1)) && !(isDigit(t, f.start()) && isSign(t, f.start() - 1) && isDigit(t, f.start() - 2))
                && !DAY_AND_MONTH.matcher(t.substring(f.start(), f.end())).matches());
    }

    private List<FlatFacts> find(String t, Predicate<Found> counts) {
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
        return found.stream().filter(f -> found.stream().noneMatch(o -> o.start() <= f.start() && o.end() >= f.end() && o.end() - o.start() > f.end() - f.start())).map(Found::flats)
                .flatMap(Collection::stream).distinct().toList();
    }

    private static int endOfWord(String t, int start) {
        int end = start;
        while (isWordChar(t, end)) {
            end++;
        }
        return end;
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
