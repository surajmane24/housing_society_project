package com.hsp.auth.service;

import com.hsp.people.event.AccessEnded;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Ends all sessions of a person whose access was closed, inside the publisher's transaction (BR-9, AC-6.6). */
@Component
public class AccessEndedListener {

    private final SessionService sessions;

    public AccessEndedListener(SessionService sessions) {
        this.sessions = sessions;
    }

    @EventListener
    public void onAccessEnded(AccessEnded event) {
        sessions.endAllSessions(event.personId(), event.reason());
    }
}
