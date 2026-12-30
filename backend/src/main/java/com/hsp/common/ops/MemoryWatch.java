package com.hsp.common.ops;

import com.hsp.common.ops.ContainerMemory.Sample;
import com.hsp.common.ops.MemoryTrend.Event;
import com.hsp.common.ops.OperatorWarnings.Kind;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Looks at the memory of this server once a minute and warns the operator (AC-B073.2, .3). When: {@link MemoryTrend}. What is counted: {@link ContainerMemory}. */
@Component
@EnableScheduling
public class MemoryWatch {

    private static final Logger log = LoggerFactory.getLogger(MemoryWatch.class);

    private final OperatorWarnings warnings;
    private final ContainerMemory memory;
    private final Clock clock;
    private final boolean on;
    private final MemoryTrend trend;

    @org.springframework.beans.factory.annotation.Autowired
    public MemoryWatch(OperatorWarnings warnings, OpsProperties settings, Clock clock, Environment environment) {
        this(warnings, new ContainerMemory(settings.memoryLimitMb()), clock, settings.memoryWatch() && !environment.containsProperty("hsp.command"));
    }

    MemoryWatch(OperatorWarnings warnings, ContainerMemory memory, Clock clock, boolean on) {
        this.warnings = warnings;
        this.memory = memory;
        this.clock = clock;
        this.on = on;
        this.trend = new MemoryTrend(clock.instant());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void afterTheStart() {
        if (on && memory.read().isEmpty()) {
            log.info("The memory of this server is not watched: there is no limit of a container, and HSP_MEMORY_LIMIT_MB is not set");
        }
    }

    @Scheduled(initialDelay = 1, fixedRate = 1, timeUnit = TimeUnit.MINUTES)
    public void everyMinute() {
        if (on) {
            look();
        }
    }

    void look() {
        Optional<Sample> sample = memory.read();
        if (sample.isEmpty()) {
            return;
        }
        long used = sample.get().usedMb();
        long limit = sample.get().limitMb();
        for (Event e : trend.add(clock.instant(), used, limit)) {
            if (!e.begins()) {
                warnings.memoryEnded(e.kind(), used, limit);
            } else if (e.kind() == Kind.MEMORY_HIGH) {
                warnings.memory(e.kind(), used, limit, "The memory was above " + MemoryTrend.HIGH_PERCENT + " % of its limit for " + MemoryTrend.HIGH_SAMPLES + " minutes.");
            } else {
                warnings.memory(e.kind(), used, limit, "The memory has risen by " + MemoryTrend.RISE_MB + " MB or more in the last " + MemoryTrend.HOURS + " hours.");
            }
        }
    }
}
