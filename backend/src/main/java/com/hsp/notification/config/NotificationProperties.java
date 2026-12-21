package com.hsp.notification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.notification.*} of the worker (design 5.3, 5.4, 8.4). Defaults are the design's numbers; tests switch the worker off and
 * call it themselves. The Template settings ({@code template-bundles}, {@code approved-languages}) are read by {@code TemplateCatalogue}.
 *
 * @param workerEnabled the background loop runs (false in tests)
 * @param requestBatch requests expanded in one transaction (50)
 * @param deliveryBatch Deliveries claimed at once (50)
 * @param lease how long a claimed Delivery belongs to this server (2 minutes; a provider call takes at most 10 s)
 * @param sendThreads provider calls at the same time (4)
 * @param sendWait the longest the worker waits for one provider call before it counts as interrupted (30 s)
 * @param pollInterval the loop looks for due work at least this often (5 s); a commit with new requests wakes it at once
 */
@ConfigurationProperties("hsp.notification")
public record NotificationProperties(Boolean workerEnabled, Integer requestBatch, Integer deliveryBatch, Duration lease,
        Integer sendThreads, Duration sendWait, Duration pollInterval) {

    public NotificationProperties {
        workerEnabled = workerEnabled == null || workerEnabled;
        requestBatch = requestBatch == null ? 50 : requestBatch;
        deliveryBatch = deliveryBatch == null ? 50 : deliveryBatch;
        lease = lease == null ? Duration.ofMinutes(2) : lease;
        sendThreads = sendThreads == null ? 4 : sendThreads;
        sendWait = sendWait == null ? Duration.ofSeconds(30) : sendWait;
        pollInterval = pollInterval == null ? Duration.ofSeconds(5) : pollInterval;
    }
}
