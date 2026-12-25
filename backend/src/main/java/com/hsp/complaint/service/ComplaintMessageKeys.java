package com.hsp.complaint.service;

import com.hsp.complaint.entity.ReminderKind;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The request keys of the messages about complaints: the same key is one message, however often it is asked for (design 8.2). The only class that builds or reads
 * such a key.
 */
public final class ComplaintMessageKeys {

    /** Comments of one direction inside one window are one message (AC-14.5). */
    static final Duration COMMENT_WINDOW = Duration.ofMinutes(10);

    private static final Pattern REMINDER = Pattern.compile("c:([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}):r:([A-Z_]{1,14}):(\\d{1,12})");

    /** To whom a comment goes. */
    public enum Direction {
        TO_RAISER("R"),
        TO_HANDLERS("H");

        private final String letter;

        Direction(String letter) {
            this.letter = letter;
        }
    }

    /** A reminder: about which complaint, which kind, and for which target moment. */
    public record Reminder(UUID complaint, ReminderKind kind, Instant target) {}

    private ComplaintMessageKeys() {}

    public static String raised(UUID complaint) {
        return "c:" + complaint + ":raised";
    }

    /** One step, named by its entry. */
    public static String step(UUID complaint, UUID entry) {
        return "c:" + complaint + ":e:" + entry;
    }

    public static String comment(UUID complaint, Direction to, Instant at) {
        return "c:" + complaint + ":cm:" + to.letter + ":" + Math.floorDiv(at.getEpochSecond(), COMMENT_WINDOW.toSeconds());
    }

    /** Targets are whole seconds, so nothing of the moment is lost. */
    public static String reminder(UUID complaint, ReminderKind kind, Instant target) {
        return "c:" + complaint + ":r:" + kind + ":" + target.getEpochSecond();
    }

    /** @param monday the day of the summary in India */
    public static String summary(LocalDate monday) {
        return "summary:" + monday;
    }

    /** The reminder a key names; empty for every other key. */
    public static Optional<Reminder> readReminder(String key) {
        Matcher m = key == null ? null : REMINDER.matcher(key);
        if (m == null || !m.matches()) {
            return Optional.empty();
        }
        for (ReminderKind kind : ReminderKind.values()) {
            if (kind.name().equals(m.group(2))) {
                return Optional.of(new Reminder(UUID.fromString(m.group(1)), kind, Instant.ofEpochSecond(Long.parseLong(m.group(3)))));
            }
        }
        return Optional.empty();
    }
}
