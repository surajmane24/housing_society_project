package com.hsp.common.limit;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.limits.*}: the figures of the request limits (B-004), all in {@code application.yml}. {@code StartupSettingsGuard} checks their ranges.
 *
 * @param limits by the name of the limit
 */
@ConfigurationProperties("hsp")
public record LimitProperties(Map<String, Figures> limits) {

    /** @param society null: no limit for the whole society */
    public record Figures(int person, Duration personWindow, Integer society, Duration societyWindow) {}

    public LimitProperties {
        limits = limits == null ? Map.of() : Map.copyOf(limits);
    }

    /** @throws IllegalStateException when the settings do not name it: a limit without a figure must not start */
    public Figures of(String name) {
        Figures figures = limits.get(name);
        if (figures == null) {
            throw new IllegalStateException("hsp.limits." + name + " is not set");
        }
        return figures;
    }
}
