package com.hsp.notification.device;

import com.hsp.auth.event.SessionsEnded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * AC-7.4 (design 8.3): when sessions end (logout, log out everywhere, deactivation, number change), their phone registrations are
 * deleted at once, in the same transaction, so the phone gets no more pushes for that person. Registrations in another society of the
 * same person are not visible here (row-level security); they never get a push either, because a registration counts only while its
 * session is open ({@link DeviceStore}), and they go with the session rows by cascade.
 */
@Component
public class SessionsEndedListener {

    private static final Logger log = LoggerFactory.getLogger(SessionsEndedListener.class);

    private final DeviceRegistrationService devices;

    public SessionsEndedListener(DeviceRegistrationService devices) {
        this.devices = devices;
    }

    @EventListener
    public void onSessionsEnded(SessionsEnded event) {
        int n = devices.removeOfSessions(event.sessionIds());
        if (n > 0) {
            log.info("{} phone registrations removed with {} ended sessions", n, event.sessionIds().size());
        }
    }
}
