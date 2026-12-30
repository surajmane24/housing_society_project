package com.hsp.common.export;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.export.*} (F-012 BR-12, Q19, Q22): the limits of the exports, with a default each, so no environment must set one.
 *
 * @param maxConcurrent    files one server makes at the same moment (2)
 * @param slotWait         how long the next one waits for a place (10 s)
 * @param perPersonPerHour files of one person in any 60 minutes, on all servers (30)
 * @param timeLimit        for one file (120 s)
 * @param maxRows          the longest table of a file
 * @param maxDays          the longest period of a file
 */
@ConfigurationProperties("hsp.export")
public record ExportProperties(Integer maxConcurrent, Duration slotWait, Integer perPersonPerHour, Duration timeLimit, MaxRows maxRows, MaxDays maxDays) {

    /** @param dues flats in the dues file (10,000); {@code pdf}: rows of any PDF (2,000); {@code payments}: 50,000; {@code expenses}: 20,000 */
    public record MaxRows(Integer pdf, Integer dues, Integer payments, Integer expenses) {
        public MaxRows {
            pdf = pdf == null ? 2_000 : pdf;
            dues = dues == null ? 10_000 : dues;
            payments = payments == null ? 50_000 : payments;
            expenses = expenses == null ? 20_000 : expenses;
        }
    }

    /** @param payments from the first to the last day of the payments file (366) */
    public record MaxDays(Integer payments) {
        public MaxDays {
            payments = payments == null ? 366 : payments;
        }
    }

    public ExportProperties {
        maxConcurrent = maxConcurrent == null ? 2 : maxConcurrent;
        slotWait = slotWait == null ? Duration.ofSeconds(10) : slotWait;
        perPersonPerHour = perPersonPerHour == null ? 30 : perPersonPerHour;
        timeLimit = timeLimit == null ? Duration.ofSeconds(120) : timeLimit;
        maxRows = maxRows == null ? new MaxRows(null, null, null, null) : maxRows;
        maxDays = maxDays == null ? new MaxDays(null) : maxDays;
    }
}
