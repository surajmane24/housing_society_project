package com.hsp.notification.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.notification.*} of the worker (design 5.3, 5.4, 8.4). Defaults are the design's numbers; tests switch the worker off and
 * call it themselves. The Template settings ({@code template-bundles}, {@code approved-languages},
 * {@code unapproved-bundles}) are read by {@code TemplateCatalogue}.
 *
 * @param workerEnabled the background loop runs (false in tests)
 * @param requestBatch requests expanded in one transaction (50)
 * @param deliveryBatch Deliveries claimed at once (50)
 * @param lease how long a claimed Delivery belongs to this server (2 minutes; a provider call takes at most 10 s)
 * @param sendThreads provider calls at the same time (4)
 * @param sendWait the longest the worker waits for one provider call before it counts as interrupted (30 s)
 * @param stopWait how long an ordinary stop of the server waits for the messages that are being sent, in all (15 s, B-115); with the wait of the web server and
 *     10 s it must fit into {@code stop_grace_period} of infra/server/compose.yaml
 * @param pollInterval the loop looks for due work at least this often (5 s); a commit with new requests wakes it at once
 */
@ConfigurationProperties("hsp.notification")
public record NotificationProperties(Boolean workerEnabled, Integer requestBatch, Integer deliveryBatch, Duration lease,
        Integer sendThreads, Duration sendWait, Duration stopWait, Duration pollInterval) {

    public NotificationProperties {
        workerEnabled = workerEnabled == null || workerEnabled;
        requestBatch = requestBatch == null ? 50 : requestBatch;
        deliveryBatch = deliveryBatch == null ? 50 : deliveryBatch;
        lease = lease == null ? Duration.ofMinutes(2) : lease;
        sendThreads = sendThreads == null ? 4 : sendThreads;
        sendWait = sendWait == null ? Duration.ofSeconds(30) : sendWait;
        stopWait = stopWait == null ? Duration.ofSeconds(15) : stopWait;
        pollInterval = pollInterval == null ? Duration.ofSeconds(5) : pollInterval;
        // M-1 (Manager ruling B4 a, slice E T-E0b): a call may start only until lease - 2 x send-wait (DeliveryWorker.startBy); with a
        // smaller lease nothing would ever be sent and every round would put everything back. Refused in every profile.
        if (stopWait.isNegative()) {
            throw new IllegalStateException("hsp.notification.stop-wait must not be negative (is " + stopWait + ")");
        }
        if (sendWait.isNegative() || sendWait.isZero()) {
            throw new IllegalStateException("hsp.notification.send-wait must be above 0 (is " + sendWait + "); hsp.notification.lease is " + lease);
        }
        if (lease.compareTo(sendWait.multipliedBy(2)) <= 0) {
            throw new IllegalStateException("hsp.notification.lease (" + lease + ") must be more than twice hsp.notification.send-wait (" + sendWait
                    + "), else no Delivery can ever start");
        }
    }
}
