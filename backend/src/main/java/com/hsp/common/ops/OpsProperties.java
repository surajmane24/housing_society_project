package com.hsp.common.ops;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.ops.*} (B-073, design 8.2).
 *
 * @param operatorEmail  the warnings go there; blank = only the line in the log
 * @param serverName     how a warning names this server; blank = its host name
 * @param clockFailRuns  after so many runs in a row that a complaint fails, the operator is warned
 * @param memoryWatch    whether this server looks at its memory once a minute
 * @param memoryLimitMb  the limit when the container has none; 0 = none
 * @param mailTries      the pauses before each try to hand over a warning mail
 */
@ConfigurationProperties("hsp.ops")
public record OpsProperties(String operatorEmail, String serverName, int clockFailRuns, boolean memoryWatch, int memoryLimitMb, List<Duration> mailTries) {

    private static final int NAME_MAX = 40;

    public OpsProperties {
        operatorEmail = operatorEmail == null ? "" : operatorEmail.strip();
        String name = serverName == null || serverName.isBlank() ? hostName() : serverName;
        // it is a part of the key of a warning and stands in a mail
        name = name.strip().replaceAll("[^A-Za-z0-9._-]", "-");
        serverName = name.length() > NAME_MAX ? name.substring(0, NAME_MAX) : name;
        if (clockFailRuns < 1 || memoryLimitMb < 0) {
            throw new IllegalArgumentException("hsp.ops.clock-fail-runs must be positive and hsp.ops.memory-limit-mb not negative");
        }
        mailTries = mailTries == null || mailTries.isEmpty() ? List.of(Duration.ZERO) : List.copyOf(mailTries);
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "server";
        }
    }
}
