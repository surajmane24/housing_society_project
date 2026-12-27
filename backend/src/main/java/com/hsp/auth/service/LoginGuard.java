package com.hsp.auth.service;

import com.hsp.auth.store.LoginCodeStore;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a change of the login address has to do with logins (F-025 design 5.8), and the only way from {@code com.hsp.account} into {@code auth}. Codes
 * and logins of a number run one after the other under the lock {@code otp-mobile}; a change takes the same lock, before every other lock (design
 * 7.3), so a login is either finished before the change, and its session is ended by it, or starts after it, and finds its code cancelled.
 */
@Service
public class LoginGuard {

    private final LoginCodeStore codes;
    private final SessionService sessions;
    private final KnownDevices devices;
    private final AdvisoryLock locks;
    private final HmacHasher hasher;
    private final Clock clock;

    public LoginGuard(LoginCodeStore codes, SessionService sessions, KnownDevices devices, AdvisoryLock locks, HmacHasher hasher, Clock clock) {
        this.codes = codes;
        this.sessions = sessions;
        this.devices = devices;
        this.locks = locks;
        this.hasher = hasher;
        this.clock = clock;
    }

    /** Until the end of the caller's transaction no code is asked for or used with this number. Take it before any other lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(MobileNumber mobile) {
        locks.lock(lockKey(hasher.mobileHash(mobile)));
    }

    /**
     * In the transaction of the change, under {@link #lock}: every open login code of the number stops working, and the sessions of the person end
     * (AC-8.6, 9.4).
     *
     * @param keepSession the session in which the person himself made the change, or null: then every session ends
     * @param byOther somebody else made the change: the devices of the person are not known any more (AC-12.3)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void afterAddressChange(UUID personId, MobileNumber mobile, UUID keepSession, boolean byOther) {
        codes.cancelOpen(hasher.mobileHash(mobile), clock.instant());
        sessions.endSessionsExcept(personId, keepSession, "EMAIL_CHANGED");
        if (byOther) {
            devices.forget(personId);
        }
    }

    static String lockKey(String mobileHash) {
        return "otp-mobile:" + mobileHash;
    }
}
