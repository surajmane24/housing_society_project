package com.hsp.notification.service;

import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.delivery.NotificationDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * B-115 (D-43): the ordinary stop of everything that sends, on a server and at the end of an operator command. Spring calls it after the web server has ended its
 * requests and before any bean is destroyed, so the database is still open:
 * <ol>
 *   <li>nothing new is taken, and what was taken and has not started goes back to the queue;</li>
 *   <li>what is being sent is waited for, {@code hsp.notification.stop-wait} in all, and its result is recorded;</li>
 *   <li>what still runs then is ended. Nobody knows whether it went out, so it ends as Interrupted after the next start and is not sent again.</li>
 * </ol>
 */
@Component
public class NotificationStop implements SmartLifecycle {

    /** Below the web server and its wait for running requests (DEFAULT_PHASE minus 1024 and 2048): a higher phase stops earlier. */
    static final int PHASE = DEFAULT_PHASE - 4096;
    private static final Logger log = LoggerFactory.getLogger(NotificationStop.class);

    private final NotificationWorker worker;
    private final DeliveryWorker deliveries;
    private final NotificationDispatcher dispatcher;
    private final NotificationProperties properties;
    private volatile boolean running;

    public NotificationStop(NotificationWorker worker, DeliveryWorker deliveries, NotificationDispatcher dispatcher, NotificationProperties properties) {
        this.worker = worker;
        this.deliveries = deliveries;
        this.dispatcher = dispatcher;
        this.properties = properties;
    }

    /** The loop of the worker starts itself when the application is ready; this only says that there is something to stop. */
    @Override
    public void start() {
        running = true;
    }

    @Override
    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        long deadline = System.nanoTime() + properties.stopWait().toNanos();
        worker.stopTaking();
        dispatcher.stopTaking();
        deliveries.stopTaking();
        boolean done = false;
        try {
            // the dispatcher and the loop first: they wait for the results of their own rounds
            done = dispatcher.awaitResults(deadline) & worker.awaitEnd(deadline) & deliveries.awaitResults(deadline);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!done) {
            log.warn("The stop did not wait longer than {} for messages that are being sent: their result is not known, and they are not sent again", properties.stopWait());
        }
        deliveries.end();
        dispatcher.end();
        worker.end();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }

    /** A stop is final. */
    @Override
    public boolean isPauseable() {
        return false;
    }
}
