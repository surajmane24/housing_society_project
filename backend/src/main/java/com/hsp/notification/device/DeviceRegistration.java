package com.hsp.notification.device;

import java.util.UUID;

/**
 * One installed phone app logged in as one member (design 0.2 "Device registration", table {@code device_registration}). Not a JPA
 * entity: only {@link DeviceStore} reads and writes the table. The push token is secret-like (C-8, trap 9): it never goes into an
 * answer, a log, an attempt row or {@link #toString()}. {@code pushToken} is null when this server cannot read it (B-044: its key is not here).
 */
public record DeviceRegistration(UUID id, UUID memberId, UUID installationId, Platform platform, String pushToken, String appLanguage) {

    /** The phone's system; each has its provider (FCM for Android, APNs for iOS: ADR-016, D-6). */
    public enum Platform {
        ANDROID(Provider.FCM),
        IOS(Provider.APNS);

        private final Provider provider;

        Platform(Provider provider) {
            this.provider = provider;
        }

        public Provider provider() {
            return provider;
        }
    }

    /** Who carries the push to the phone. */
    public enum Provider {
        FCM,
        APNS
    }

    public Provider provider() {
        return platform.provider();
    }

    /** Ids only, never the token (trap 9). */
    @Override
    public String toString() {
        return "DeviceRegistration[" + id + " " + platform + "]";
    }
}
