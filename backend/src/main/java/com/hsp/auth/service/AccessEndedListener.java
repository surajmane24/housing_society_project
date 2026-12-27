package com.hsp.auth.service;

import com.hsp.people.event.AccessEnded;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Ends all sessions of a person whose access was closed, and forgets his known devices (F-025 AC-12.3), inside the publisher's transaction (BR-9, AC-6.6). */
@Component
public class AccessEndedListener {

    private final SessionService sessions;
    private final KnownDevices devices;

    public AccessEndedListener(SessionService sessions, KnownDevices devices) {
        this.sessions = sessions;
        this.devices = devices;
    }

    @EventListener
    public void onAccessEnded(AccessEnded event) {
        sessions.endAllSessions(event.personId(), event.reason());
        devices.forget(event.personId());
    }
}
