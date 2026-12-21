package com.hsp.notification.delivery;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.Priority;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Provider;
import java.util.UUID;

/**
 * Sends one push to one phone (design 5.7): {@code FcmPushSender} (Android), {@code ApnsPushSender} (iOS) or the
 * {@code RecordingPushSender} stand-in. Called by {@link PushChannelSender} on the Delivery worker's threads, outside a transaction.
 *
 * <p>The answer is a {@link SendResult}: accepted; temporary only when the phone surely did not get the message (no connection, the
 * provider said "busy" or "try later"), because a temporary failure is sent again; permanent for everything else, also when it is not
 * known whether the provider took the message (no answer in time after the request went out: {@code TIMEOUT}), so a phone never gets
 * the same push twice (R-1). A registration the provider no longer knows is permanent {@code DEVICE_NOT_REGISTERED} (AC-7.5).
 * Implementations never log the token, the title, the body or the provider's answer text (AC-18.3, design 7.4).
 */
public interface PushSender {

    /** True when this sender carries pushes of the provider. */
    boolean handles(Provider provider);

    /** False when the provider's settings are missing on this server (its phones are {@code NOT_SET_UP}). */
    boolean isSetUp();

    /** What the start-up line shows for this sender (AC-19.2): {@code recording}, {@code FCM}, {@code APNs}. */
    String label();

    SendResult send(DeviceRegistration phone, PushMessage message);

    /**
     * What a push carries (AC-7.8): the title and the body as stored on the Delivery (already cut and cleaned, AC-2.5) and the Inbox
     * item id; nothing else. Priority sets the provider's delivery priority (Android HIGH / NORMAL, APNs 10 / 5).
     */
    record PushMessage(String title, String body, UUID inboxItemId, Priority priority) {

        /** Never the texts (AC-18.3). */
        @Override
        public String toString() {
            return "PushMessage[" + priority + " item " + inboxItemId + "]";
        }
    }
}
