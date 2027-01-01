package com.hsp.common.time;

import com.hsp.common.text.TextRules;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a date that somebody else wrote, always with the day first (F-012.1 AC-3.3): {@code 03/04/2026} is 3 April. Also {@code 03-04-26}, {@code 03.04.2026},
 * {@code 03-Apr-2026}, {@code 3 Apr 2026}; a time behind the date is left out. A day that does not exist or a year outside 2000 to 2099 is not read.
 */
public final class DayFirstDate {

    private static final List<String> MONTHS = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");
    private static final List<String> FULL = List.of("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december");
    private static final String YEAR = "([0-9]{4}|[0-9]{2})";
    private static final String TIME = "(?:[ T]+[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?(?: ?[AP]M)?)?";
    private static final Pattern NUMBERS = Pattern.compile("([0-9]{1,2})([/.-])([0-9]{1,2})\\2" + YEAR + TIME, Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("([0-9]{1,2})([/ -])([a-z]{3,9})\\2" + YEAR + TIME, Pattern.CASE_INSENSITIVE);
    private static final int LONGEST = 40;

    private DayFirstDate() {}

    /** Empty when the text is not exactly one date; also for null and blank. */
    public static Optional<LocalDate> parse(String text) {
        String t = TextRules.strip(text);
        if (t == null || t.isEmpty() || t.length() > LONGEST) {
            return Optional.empty();
        }
        Matcher m = NUMBERS.matcher(t);
        if (m.matches()) {
            return date(m.group(4), Integer.parseInt(m.group(3)), m.group(1));
        }
        m = NAME.matcher(t);
        return m.matches() ? date(m.group(4), month(m.group(3)), m.group(1)) : Optional.empty();
    }

    /** The same border for a date that a spreadsheet gives as a date. */
    public static boolean isPossible(LocalDate date) {
        return date.getYear() >= 2000 && date.getYear() <= 2099;
    }

    private static int month(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int i = n.length() == 3 ? MONTHS.indexOf(n) : n.equals("sept") ? 8 : FULL.indexOf(n);
        return i + 1; // 0 is no month
    }

    private static Optional<LocalDate> date(String year, int month, String day) {
        try {
            LocalDate d = LocalDate.of(year.length() == 2 ? 2000 + Integer.parseInt(year) : Integer.parseInt(year), month, Integer.parseInt(day));
            return isPossible(d) ? Optional.of(d) : Optional.empty();
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
