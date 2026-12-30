package com.hsp.common.ops;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.ops.MemoryTrend.Event;
import com.hsp.common.ops.OperatorWarnings.Kind;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToLongFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AC-B073.2, .3 (D-29): when the memory is worth a warning, fed with one sample a minute; and what is counted as memory. */
class MemoryWatchTest {

    private static final long LIMIT = 1000;
    private static final Instant START = Instant.parse("2027-01-01T00:00:00Z");

    private final MemoryTrend trend = new MemoryTrend(START);
    private int minute;

    /** Goes on for so many minutes; what happened, as "minute kind begins". */
    private List<String> feed(int minutes, IntToLongFunction usedMb) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < minutes; i++, minute++) {
            for (Event e : trend.add(START.plus(Duration.ofMinutes(minute)), usedMb.applyAsLong(minute), LIMIT)) {
                out.add(minute + " " + e.kind() + " " + e.begins());
            }
        }
        return out;
    }

    /** Only the events about a rising memory. */
    private List<String> rising(int minutes, IntToLongFunction usedMb) {
        return feed(minutes, usedMb).stream().filter(e -> e.contains(Kind.MEMORY_RISING.name())).toList();
    }

    // ---- above 90 % ----

    @Test
    void fiveMinutesAboveNinetyPercent() {
        assertThat(feed(4, m -> 901)).isEmpty();
        assertThat(feed(1, m -> 900)).as("90 % itself is not above").isEmpty();
        assertThat(feed(4, m -> 950)).isEmpty();
        assertThat(feed(1, m -> 950)).containsExactly("9 MEMORY_HIGH true");
        assertThat(feed(59, m -> 950)).isEmpty();
        assertThat(feed(1, m -> 950)).as("again after an hour; the table lets one a day through").containsExactly("69 MEMORY_HIGH true");
    }

    @Test
    void itEndsAfterFifteenMinutesBelowEightyFivePercent() {
        feed(5, m -> 950);
        assertThat(feed(60, m -> 870)).as("between 85 and 90 it has not ended").isEmpty();
        assertThat(feed(14, m -> 849)).isEmpty();
        assertThat(feed(1, m -> 850)).isEmpty();
        assertThat(feed(15, m -> 849)).isEmpty();
        assertThat(feed(1, m -> 849)).containsExactly("95 MEMORY_HIGH false");
        assertThat(feed(100, m -> 849)).as("once").isEmpty();
    }

    /** After a restart nobody knows whether the server had warned before: 15 good minutes say so once, and the table knows whether there is something to end. */
    @Test
    void aNewStartEndsTheWarningOfTheOneBefore() {
        assertThat(feed(300, m -> 500)).containsExactly("15 MEMORY_HIGH false");
    }

    // ---- rising ----

    /** 6 MB an hour, with a garbage collection every 7 minutes: seen after 6 hours of warm-up and 13 full hours. */
    @Test
    void theLowestOfEveryHourRises() {
        List<String> events = rising(24 * 60, m -> 300 + m / 10 + (m % 7) * 20);
        assertThat(events).isNotEmpty().allMatch(e -> e.endsWith("true"));
        assertThat(events.getFirst()).isEqualTo((6 + 13) * 60 + " MEMORY_RISING true");
    }

    @Test
    void aSmallWaveOfTheDayIsNoRise() {
        assertThat(rising(48 * 60, m -> 500 + Math.round(25 * Math.sin(m / 720.0 * Math.PI)) + m % 5)).noneMatch(e -> e.endsWith("true"));
    }

    @Test
    void lessThanSixtyMegabytesInTwelveHoursIsNoRise() {
        assertThat(rising(30 * 60, m -> 300 + m / 60 * 4)).noneMatch(e -> e.endsWith("true"));
    }

    @Test
    void oneStepIsNoRise() {
        assertThat(rising(30 * 60, m -> m < 12 * 60 ? 300 : 500)).noneMatch(e -> e.endsWith("true"));
    }

    /** The first 6 hours fill the caches. */
    @Test
    void theFirstSixHoursDoNotCount() {
        assertThat(rising(40 * 60, m -> 300 + Math.min(m, 6 * 60))).noneMatch(e -> e.endsWith("true"));
    }

    @Test
    void theRiseEndsTwelveHoursAfterTheLastHourThatShowedIt() {
        List<String> events = rising(72 * 60, m -> 300 + Math.min(m, 24 * 60) / 10);
        int last = events.stream().filter(e -> e.endsWith("true")).mapToInt(e -> Integer.parseInt(e.split(" ")[0])).max().orElseThrow();
        assertThat(events.stream().filter(e -> e.endsWith("false"))).containsExactly((last + 12 * 60) + " MEMORY_RISING false");
    }

    // ---- what is counted ----

    @Test
    void theMemoryOfTheContainerWithoutTheFilesLinuxKeeps(@TempDir Path dir) throws Exception {
        Path status = Files.writeString(dir.resolve("status"), "Name:\tjava\nVmRSS:\t  204800 kB\n");
        assertThat(new ContainerMemory(dir, status, 0).read()).as("no container and no setting").isEmpty();
        assertThat(new ContainerMemory(dir, status, 1712).read()).contains(new ContainerMemory.Sample(200, 1712));
        Files.writeString(dir.resolve("memory.max"), "max\n");
        Files.writeString(dir.resolve("memory.current"), (900L << 20) + "\n");
        Files.writeString(dir.resolve("memory.stat"), "anon 1\nfile 5\ninactive_file " + (150L << 20) + "\nactive_file 7\n");
        assertThat(new ContainerMemory(dir, status, 0).read()).isEmpty();
        assertThat(new ContainerMemory(dir, status, 1712).read()).contains(new ContainerMemory.Sample(750, 1712));
        Files.writeString(dir.resolve("memory.max"), (1000L << 20) + "\n");
        assertThat(new ContainerMemory(dir, status, 1712).read()).as("the limit of the container counts").contains(new ContainerMemory.Sample(750, 1000));
        Files.writeString(dir.resolve("memory.current"), "nonsense");
        assertThat(new ContainerMemory(dir, status, 1712).read()).isEmpty();
    }
}
