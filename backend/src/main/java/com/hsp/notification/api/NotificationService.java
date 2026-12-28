package com.hsp.notification.api;

import java.util.List;

/**
 * The one entry point for every feature (BR-1, D-1). Every method must run inside the caller's transaction (a call outside one is
 * a programming error). {@code request} writes one outbox row and nothing else; the Notifications are made after the commit by
 * the worker (AC-1.1, AC-1.2). Same type and request key again = no new row (AC-1.3).
 */
public interface NotificationService {

    /** One request; true when it was new, false when the same type and key already existed. */
    boolean request(NotificationRequest request);

    /** Many requests in one batch (a bill run); the number that were new. */
    int requestAll(List<NotificationRequest> requests);

    /**
     * Writes the request and expands it in the caller's transaction (design 5.2 step 3): the Recipients are known when the call
     * returns (dues reminder, test message, e-mail code). Deliveries are still sent after the commit.
     */
    List<Recipient> requestNow(NotificationRequest request);

    /**
     * B-113: takes the place of the day for one message to a former mailbox ({@link NotificationTypeDefinition.Builder#formerAddressMail()}) in the caller's
     * transaction, today or on one of the next two days. The result goes into {@link NotificationRequest.Builder#notBefore} of the request.
     *
     * @return null: today, the message goes out at once; else when it goes out
     * @throws com.hsp.common.error.HspException {@code RATE_LIMITED} with {@code limit: account-mail} when none of the three days has a place; the caller lets it
     *     through, so that nothing is changed
     */
    java.time.Instant bookFormerAddressMail();

    /**
     * The newest request of one of these types for a flat that reached at least one person (a reminder that was sent), for the line
     * "Last reminder" on the flat account (AC-13.6). Empty when there is none. No names, no texts.
     */
    java.util.Optional<LastRequest> lastRequest(java.util.UUID flatId, java.util.Collection<String> types);

    /** When a request was made and how many people it reached. */
    record LastRequest(java.time.Instant at, int recipients) {}

    /**
     * Who would get this request now, and on which Channels (design 5.2, S-40 "who will get it", AC-14.2): the same Recipient rule,
     * society switches, audience and Channel plan as the expansion, but nothing is written. Read-only; inside a transaction.
     */
    java.util.List<PreviewRecipient> preview(NotificationRequest request);

    /** One person of a preview: the relations he was selected by and, per external Channel, whether it would be sent and why not. */
    record PreviewRecipient(java.util.UUID memberId, String name, java.util.Set<com.hsp.flat.entity.LinkRelation> relations,
            java.util.Map<Channel, ChannelPreview> channels) {}

    /** {@code willSend} false comes with the reason code (for example {@code NO_DEVICE}, {@code OFF_BY_YOU}, {@code NO_CONFIRMED_EMAIL}). */
    record ChannelPreview(boolean willSend, String reason) {}

    /**
     * Per flat, the newest request of these types created after {@code since} that is still waiting or reached somebody (the limit of
     * one Dues reminder per flat per 24 h, design 5.9). Flats without one are not in the map.
     */
    java.util.Map<java.util.UUID, java.time.Instant> recentRequests(java.util.Collection<java.util.UUID> flatIds, java.util.Collection<String> types, java.time.Instant since);

    /** The request of this type and key, if it exists: when it was made and how many people it reached (0 while waiting). */
    java.util.Optional<LastRequest> find(String type, String key);

    /**
     * The in-app body of a type in a language for these Values, exactly as a Recipient would get it (S-40: the English text with the
     * committee's figures, AC-14.2; one source for the wording, D-4). Nothing is written.
     */
    String previewText(String type, String language, java.util.Map<String, Value> values);

    /**
     * What became of the e-mails of the request of this type and key: whether the mail server took them, and if not why. Empty when there is no
     * such request or it has no e-mail. For an operator command, which prints it (F-025 AC-10.2).
     */
    java.util.List<MailOutcome> mailOutcomes(String type, String key);

    /** {@code reason}: why it was not sent; when it is still {@code waiting}, why the last try did not send it (null before the first one). Null when accepted. */
    record MailOutcome(boolean accepted, boolean waiting, DeliveryReason reason) {}

    /** The society's automatic Dues reminder settings (US-11, N13 values; the defaults while never saved), for the billing job (AC-16.1, AC-16.2). */
    ReminderSettings reminderSettings();

    record ReminderSettings(boolean autoDuesReminders, int dueSoonDays, int overdueRepeatDays) {}
}
