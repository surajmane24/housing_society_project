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
import java.util.UUID;

/** Labels, numbers or names of flats, to find them as whole words in a bank text. The time depends on the length of the text, not on the number of flats. */
final class FlatWords {

    private final Map<String, List<FlatFacts>> flats = new HashMap<>();
    private final Set<String> firstWords = new HashSet<>();
    private int longest;

    /** @param end behind the last character */
    record Found(int start, int end, List<FlatFacts> flats) {

        boolean isOf(UUID flat) {
            return flats.stream().anyMatch(f -> f.id().equals(flat));
        }
    }

    void add(String text, FlatFacts flat) {
        String key = text.toLowerCase(Locale.ROOT);
        flats.computeIfAbsent(key, k -> new ArrayList<>()).add(flat);
        firstWords.add(key.substring(0, endOfWord(key, 0)));
        longest = Math.max(longest, key.length());
    }

    /** What is a part of something longer does not count: of {@code 12/B} only flat {@code 12/B}, if there is also a flat {@code 12}. */
    List<FlatFacts> in(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        return find(t).stream().map(Found::flats).flatMap(Collection::stream).distinct().toList();
    }

    /**
     * Every place where an entry stands as a whole word, the longest one at each place ({@code 12/B} before {@code 12}).
     *
     * @param t in small letters
     */
    List<Found> find(String t) {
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
                    if (here != null) {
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

    static int endOfWord(String t, int start) {
        int end = start;
        while (isWordChar(t, end)) {
            end++;
        }
        return end;
    }

    static int beginOfWord(String t, int end) {
        int begin = end;
        while (isWordChar(t, begin - 1)) {
            begin--;
        }
        return begin;
    }

    /** Letters, digits and the signs of Devanagari, the same as in {@link LineTexts}. */
    static boolean isWordChar(String t, int i) {
        if (i < 0 || i >= t.length()) {
            return false;
        }
        int type = Character.getType(t.charAt(i));
        return Character.isLetterOrDigit(t.charAt(i)) || type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.SURROGATE;
    }
}
