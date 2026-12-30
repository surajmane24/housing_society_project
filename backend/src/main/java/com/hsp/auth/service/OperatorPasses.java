package com.hsp.auth.service;

import com.hsp.auth.store.OperatorPassStore;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.LoginAccess;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The second way for a code request to be "known" (B-089, ADR-006 amendment of 2026-12-28, D-25; the first is {@link KnownDevices}): the operator
 * opened a number for one network address, after he called the registered number back. For 30 minutes a request for this number from this address may
 * use what a known device may use, and nothing more. Requests from every other address are answered as before, so nobody else learns of it. A pass is
 * no login: codes go to the registered mailbox as always.
 */
@Service
public class OperatorPasses {

    public static final Duration OPEN_FOR = Duration.ofMinutes(30);

    private final OperatorPassStore store;
    private final AccessDirectory directory;
    private final AdvisoryLock locks;
    private final AuditLog audit;
    private final HmacHasher hasher;
    private final Clock clock;

    public OperatorPasses(OperatorPassStore store, AccessDirectory directory, AdvisoryLock locks, AuditLog audit, HmacHasher hasher, Clock clock) {
        this.store = store;
        this.directory = directory;
        this.locks = locks;
        this.audit = audit;
        this.hasher = hasher;
        this.clock = clock;
    }

    /**
     * For the command {@code free-number} only, inside the society of the person and as the operator. A number is open for one address at a time: the
     * command given again replaces the pass. Refused when a code could not help: the person may not log in, or has no address a code could go to.
     */
    @Transactional
    public void open(MobileNumber mobile, NetworkAddress address) {
        String mobileHash = hasher.mobileHash(mobile);
        locks.lock(LoginGuard.lockKey(mobileHash));
        Instant now = clock.instant();
        LoginAccess person = directory.findForLogin(mobile, now).orElseThrow(() -> new HspException(ErrorCode.INVALID_STATE,
                "This person cannot log in: the access was ended, or the invite is over"));
        if (EmailAddress.parse(person.email()).isEmpty()) {
            throw new HspException(ErrorCode.INVALID_STATE, "This person has no e-mail address a code could go to. Use change-email");
        }
        store.end(mobileHash);
        store.insert(mobileHash, hasher.networkHash(address.value()), person.access().personId(), now, now.plus(OPEN_FOR));
        audit.record(AuditAction.NUMBER_FREED, person.access().societyId(), new AuditLog.Target("person", person.access().personId()), Map.of());
    }

    /** One statement for every request, whoever asks. */
    boolean isOpen(String mobileHash, String addressHash, Instant now) {
        return store.isOpen(mobileHash, addressHash, now);
    }

    /** The person logged in: the pass has done its work. In the transaction of the login. */
    void end(String mobileHash) {
        store.end(mobileHash);
    }
}
