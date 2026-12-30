package com.hsp.notification.device;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.SessionService;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.device.DeviceRegistration.Platform;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * N11, N12 and the removal rules of US-7 (design 5.7, D-18). A registration belongs to the member and the login session of the phone
 * app that made it; it goes with the session (logout, log out everywhere, deactivation: {@code SessionsEnded}), when another person
 * logs in on the same phone (same installation or same token, E-8), when the same token registers in another society (R-12), and
 * when the member has more than {@value #MAX_PER_MEMBER} (the oldest goes, AC-7.7). Logs carry ids only, never the token (trap 9).
 */
@Service
public class DeviceRegistrationService {

    /** AC-7.7, BR-13 of US-7: at most this many phones per person and society. */
    public static final int MAX_PER_MEMBER = 10;

    private static final Logger log = LoggerFactory.getLogger(DeviceRegistrationService.class);

    private final DeviceStore store;
    private final HmacHasher hasher;
    private final SessionService sessions;
    private final AdvisoryLock locks;
    private final Clock clock;

    public DeviceRegistrationService(DeviceStore store, HmacHasher hasher, SessionService sessions, AdvisoryLock locks, Clock clock) {
        this.store = store;
        this.hasher = hasher;
        this.sessions = sessions;
        this.locks = locks;
        this.clock = clock;
    }

    /** N11 (AC-7.1): registers (or refreshes) the phone of the caller's session. Only a session of the phone app may do it (403). */
    @Transactional
    public void register(CurrentUser user, UUID installationId, Platform platform, String pushToken, String appLanguage) {
        if (!sessions.isOpenMobileSession(user.sessionId())) {
            throw new HspException(ErrorCode.FORBIDDEN, "Device registration needs a session of the phone app");
        }
        String hash = tokenHash(pushToken);
        // the same token or installation from two requests at once, and the limit of 10: one at a time (token first, then member, then installation)
        locks.lock("push-token:" + hash);
        locks.lock("device-member:" + user.memberId());
        locks.lock("device-installation:" + user.societyId() + ":" + installationId);
        int elsewhere = store.releaseTokenElsewhere(hash);
        int replaced = store.deleteSameTokenOtherInstallation(hash, installationId);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        store.upsert(user.societyId(), user.memberId(), user.sessionId(), installationId, platform, pushToken, hash,
                appLanguage, now);
        int removed = store.keepNewest(user.memberId(), MAX_PER_MEMBER);
        log.info("Phone registered: member {}, installation {}, {}; released elsewhere {}, replaced here {}, oldest removed {}",
                user.memberId(), installationId, platform, elsewhere, replaced, removed);
    }

    /** N12 (AC-7.4): the phone calls it before the logout. Absent or another person's installation: nothing happens (204). */
    @Transactional
    public void unregister(CurrentUser user, UUID installationId) {
        int n = store.deleteOwn(user.memberId(), installationId);
        if (n > 0) {
            log.info("Phone unregistered: member {}, installation {}", user.memberId(), installationId);
        }
    }

    /** AC-7.4: logout, log out everywhere, deactivation (through the ended sessions). Joins the caller's transaction when there is one. */
    @Transactional
    public int removeOfSessions(Collection<UUID> sessionIds) {
        return store.deleteOfSessions(sessionIds);
    }

    /** The keyed hash of the token (unique per society, and the key of the release in other societies). */
    String tokenHash(String pushToken) {
        return hasher.hash("push-token|" + pushToken);
    }
}
