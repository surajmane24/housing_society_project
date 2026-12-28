package com.hsp.notification.api;

import com.hsp.common.contact.EmailAddress;
import java.util.Optional;
import java.util.UUID;

/**
 * SPI: sends the Deliveries of one external Channel (design 5.4, recipe 2.3 step 7). One bean per Channel; a Channel without a bean
 * is {@code NOT_SET_UP} (its Deliveries are Skipped, AC-8.1). Called by the Delivery worker on its own pool, never inside a
 * transaction or a feature's request; each provider call must give up after 10 s (AC-8.6). The sender maps every provider answer
 * to a {@link SendResult}; an exception counts as a permanent provider error (it is never retried, so nothing is sent twice).
 */
public interface ChannelSender {

    Channel channel();

    /** False when the settings of the Channel are missing on this server (its Deliveries are {@code SKIPPED NOT_SET_UP}). */
    default boolean isSetUp() {
        return true;
    }

    /**
     * Whether a member can be reached on this Channel at all when the Notification is made (for example {@code NO_DEVICE} for push).
     * Empty = reachable. Runs in the processing transaction, bound to the society.
     */
    default Optional<DeliveryReason> unreachable(UUID memberId) {
        return Optional.empty();
    }

    /**
     * A reason to skip the message just before the provider call, for example the e-mail daily limit (AC-18.6); empty = send it.
     * Called once per attempt, with the society set (outside a transaction), on the send thread right before {@link #send} once the call
     * has started (SEC-5): a call put back in the queue unsent never reached this. A sender that counts here counts the message it lets through,
     * once: at the first {@code attempt} only (B-114).
     */
    default Optional<DeliveryReason> skipBeforeSend(OutgoingMessage message) {
        return Optional.empty();
    }

    /** A short word for the start-up line (AC-19.2), for example {@code on} or {@code off: no mail host}; never a secret. */
    default String statusText() {
        return isSetUp() ? "on" : "off";
    }

    /** Sends one message; runs with the society of the message set (outside a transaction). */
    SendResult send(OutgoingMessage message);

    /**
     * One message to one member on this Channel: the texts as stored on the Delivery (already cut and cleaned). No address or
     * token here: the sender looks it up (e-mail address, phones), so it never travels through logs or attempt rows (AC-8.7).
     * {@code attempt}: which send of this message it is, 1 = the first one. What a sender counts for the message, it counts then (B-114).
     * The one exception is {@code addressOverride} (F-025 design 5.7): the address a request brought along in memory, else null; its text form is masked.
     */
    record OutgoingMessage(UUID societyId, UUID deliveryId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel,
            Priority priority, String type, String title, String body, int attempt, EmailAddress addressOverride) {

        /** A message to the address or the phones of the member. */
        public OutgoingMessage(UUID societyId, UUID deliveryId, UUID notificationId, UUID inboxItemId, UUID memberId, Channel channel,
                Priority priority, String type, String title, String body, int attempt) {
            this(societyId, deliveryId, notificationId, inboxItemId, memberId, channel, priority, type, title, body, attempt, null);
        }

        /** Ids only: never the texts (AC-18.3). */
        @Override
        public String toString() {
            return "OutgoingMessage[" + channel + " " + type + " delivery " + deliveryId + "]";
        }
    }

    /** The provider's answer. */
    enum Outcome {
        /** Taken by the provider: the Delivery is Sent. */
        ACCEPTED,
        /** Worth trying again later (timeout, no connection, provider busy): retried after 1, 5, 30 minutes (AC-8.2). */
        TEMPORARY_FAILURE,
        /** Will not work by trying again (address refused, device not registered): Failed at once (AC-8.3). */
        PERMANENT_FAILURE
    }

    /** {@code reason} is null for {@link Outcome#ACCEPTED} and required otherwise. */
    record SendResult(Outcome outcome, DeliveryReason reason) {

        public SendResult {
            if ((outcome == Outcome.ACCEPTED) != (reason == null)) {
                throw new IllegalArgumentException("A failure needs a reason, an acceptance has none");
            }
        }

        public static SendResult accepted() {
            return new SendResult(Outcome.ACCEPTED, null);
        }

        public static SendResult temporary(DeliveryReason reason) {
            return new SendResult(Outcome.TEMPORARY_FAILURE, reason);
        }

        public static SendResult permanent(DeliveryReason reason) {
            return new SendResult(Outcome.PERMANENT_FAILURE, reason);
        }
    }
}
