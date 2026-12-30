package com.hsp.common.limit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.Name;

/**
 * How much one caller, and one society, may have on this server at the same moment (B-107, B-120), in memory. {@code StartupSettingsGuard} checks the ranges, and
 * that one person can never use most of the database connections. The limits of "so many times in an hour" under the same prefix are in {@link LimitProperties}.
 */
@ConfigurationProperties("hsp.limits")
public record CallerPlacesProperties(RequestsAtATime requestsAtATime, FileTransfers fileTransfers, SocietyWaits societyWaits) {

    /**
     * Ordinary requests of one person, or of one network address without a login.
     *
     * @param running at work
     * @param waiting so many more wait for their turn
     * @param longestWait the setting {@code wait}
     */
    public record RequestsAtATime(int running, int waiting, @Name("wait") Duration longestWait) {}

    /** @param uploadsAtATime files that one person sends, or large bodies; {@code downloadsAtATime} stored files that he fetches */
    public record FileTransfers(int uploadsAtATime, int downloadsAtATime) {}

    /** @param waiting requests of one society that wait for a lock of the society */
    public record SocietyWaits(int waiting) {}

    public CallerPlacesProperties {
        if (requestsAtATime == null || requestsAtATime.longestWait() == null || fileTransfers == null || societyWaits == null) {
            throw new IllegalStateException("hsp.limits.requests-at-a-time, file-transfers and society-waits must be set");
        }
    }
}
