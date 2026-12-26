package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.dto.OtpResponse;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.Access;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Login codes (BR-5, BR-6, BR-7, design 5.3). A row is stored for EVERY valid number; only the sending depends on
 * whether the person may log in, and sending happens after the commit on another thread, so the answer and its time do
 * not tell known from unknown numbers.
 *
 * <p>Neither method throws inside its transaction after it has changed something: that would undo the attempt counter
 * (trap 1). The check returns an outcome and the controller turns it into an error.
 */
@Service
public class LoginCodeService {

    private static final Logger log = LoggerFactory.getLogger(LoginCodeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    /** What a check of a code gave. */
    public sealed interface LoginOutcome {
        record Success(SessionService.IssuedSession session) implements LoginOutcome {}

        record Incorrect(int triesLeft) implements LoginOutcome {}

        record NotValid() implements LoginOutcome {}

        /** The address has used up its wrong codes: refused, also a right code; no try is used (BR-6, design 14.3). */
        record TooManyWrongCodes(long retryAfterSeconds) implements LoginOutcome {}
    }

    private record Created(UUID id, String code, boolean deliverable) {}

    private final LoginCodeStore store;
    private final AccessDirectory directory;
    private final SessionService sessions;
    private final AdvisoryLock locks;
    private final AuditLog audit;
    private final HmacHasher hasher;
    private final HspAuthProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final ObjectProvider<LoginCodeSender> sender;
    private final LoginCodeDispatcher dispatcher;
    private final WrongCodeWatch watch;

    public LoginCodeService(LoginCodeStore store, AccessDirectory directory, SessionService sessions, AdvisoryLock locks,
            AuditLog audit, HmacHasher hasher, HspAuthProperties props, Clock clock, TransactionTemplate tx,
            ObjectProvider<LoginCodeSender> sender, LoginCodeDispatcher dispatcher, WrongCodeWatch watch) {
        this.store = store;
        this.directory = directory;
        this.sessions = sessions;
        this.locks = locks;
        this.audit = audit;
        this.hasher = hasher;
        this.props = props;
        this.clock = clock;
        this.tx = tx;
        this.sender = sender;
        this.dispatcher = dispatcher;
        this.watch = watch;
    }

    /** Asks for a code. 429 when a limit of BR-6 is hit; nothing is stored then. */
    public OtpResponse requestCode(MobileNumber mobile, String remoteAddress) {
        String mobileHash = hasher.hash("mobile:" + mobile.e164());
        String addressHash = hasher.hash("address:" + HmacHasher.addressKey(remoteAddress));
        Created created = tx.execute(status -> {
            // Always this order: first the number, then the address (two requests cannot wait for each other)
            locks.lock("otp-mobile:" + mobileHash);
            locks.lock("otp-address:" + addressHash);
            Instant now = clock.instant();
            // Too many wrong codes from this address: no code is sent that could not be used (design 14.3 rule 3)
            long wrongCodeWait = wrongCodeWait(addressHash, now);
            if (wrongCodeWait > 0) {
                throw new HspException(ErrorCode.TOO_MANY_WRONG_CODES, "Wrong-code limit reached").with("retryAfterSeconds", wrongCodeWait);
            }
            long wait = longestWait(mobileHash, addressHash, now);
            if (wait > 0) {
                throw new HspException(ErrorCode.RATE_LIMITED, "Limit reached").with("retryAfterSeconds", wait);
            }
            boolean deliverable = directory.findForLogin(mobile, now).isPresent();
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            UUID id = UUID.randomUUID();
            store.insert(id, mobileHash, addressHash, codeHash(id, code), deliverable, now, now.plus(props.codeTtl()));
            return new Created(id, code, deliverable);
        });
        if (created == null) {
            throw new IllegalStateException("The transaction template returned nothing");
        }
        if (created.deliverable()) {
            dispatcher.dispatch(() -> sendQuietly(mobile, created.code()));
        }
        return new OtpResponse(created.id(), mobile.masked(), props.codeTtl().toSeconds(), props.resendAfter().toSeconds());
    }

    /**
     * Checks the code of one request. The id selects the row (with the number), so a newer code of the same number does
     * not matter and a typed code is compared with this one code only. No row for id and number: not valid, no try used.
     * Never throws for a wrong code; see the class text.
     */
    public LoginOutcome login(UUID codeRequestId, MobileNumber mobile, String code, ClientType client, String remoteAddress) {
        String mobileHash = hasher.hash("mobile:" + mobile.e164());
        String addressHash = hasher.hash("address:" + HmacHasher.addressKey(remoteAddress));
        LoginOutcome outcome = tx.execute(status -> {
            Instant now = clock.instant();
            Optional<LoginCodeStore.Row> locked = store.lockByIdAndMobile(codeRequestId, mobileHash);
            if (locked.isEmpty()) {
                return new LoginOutcome.NotValid();
            }
            LoginCodeStore.Row row = locked.get();
            if (row.usedAt() != null || !row.expiresAt().isAfter(now) || row.attempts() >= props.codeMaxTries()) {
                return new LoginOutcome.NotValid();
            }
            // The code can still be used. Lock order: code row (number), then address, as in requestCode (trap 5).
            locks.lock("otp-address:" + addressHash);
            long wrongCodeWait = wrongCodeWait(addressHash, now);
            if (wrongCodeWait > 0) {
                return new LoginOutcome.TooManyWrongCodes(wrongCodeWait);
            }
            boolean match = HmacHasher.constantTimeEquals(row.codeHash(), codeHash(row.id(), code));
            Optional<Access> access = match && row.deliverable() ? directory.findForLogin(mobile, now).map(AccessDirectory.LoginAccess::access) : Optional.empty();
            if (access.isEmpty()) {
                store.addAttempt(row.id());
                store.insertFailure(addressHash, now);
                // The address only as the keyed hash: with the key an operator can check a suspected address (design 14.3 rule 5)
                audit.record(AuditAction.LOGIN_FAILED, null, null, Map.of("mobile", mobile.masked(), "addressHash", addressHash), "system");
                return new LoginOutcome.Incorrect(Math.max(0, props.codeMaxTries() - row.attempts() - 1));
            }
            store.markUsed(row.id(), now);
            SessionService.IssuedSession session = sessions.create(access.get(), client);
            directory.recordLogin(access.get().memberId());
            audit.record(AuditAction.LOGIN, access.get().societyId(), new AuditLog.Target("member", access.get().memberId()),
                    Map.of("client", client.name()), access.get().personId().toString());
            return new LoginOutcome.Success(session);
        });
        if (outcome instanceof LoginOutcome.Incorrect) {
            watch.afterWrongCode();
        }
        return outcome == null ? new LoginOutcome.NotValid() : outcome;
    }

    /** Seconds until this address may send wrong codes again; 0 = the limits of BR-6 for wrong codes are not reached. */
    private long wrongCodeWait(String addressHash, Instant now) {
        List<Instant> day = store.failuresSinceForAddress(addressHash, now.minus(Duration.ofHours(24)));
        List<Instant> hour = day.stream().filter(t -> t.isAfter(now.minus(Duration.ofMinutes(60)))).toList();
        return Math.max(waitFor(hour, props.wrongCodesPerAddressHour(), Duration.ofMinutes(60), now),
                waitFor(day, props.wrongCodesPerAddressDay(), Duration.ofHours(24), now));
    }

    private long longestWait(String mobileHash, String addressHash, Instant now) {
        List<Instant> mobileDay = store.createdSinceForMobile(mobileHash, now.minus(Duration.ofHours(24)));
        List<Instant> mobileHour = mobileDay.stream().filter(t -> t.isAfter(now.minus(Duration.ofMinutes(60)))).toList();
        List<Instant> addressHour = store.createdSinceForAddress(addressHash, now.minus(Duration.ofMinutes(60)));
        long wait = 0;
        if (!mobileDay.isEmpty()) {
            wait = Math.max(wait, seconds(Duration.between(now, mobileDay.get(mobileDay.size() - 1).plus(props.resendAfter()))));
        }
        wait = Math.max(wait, waitFor(mobileHour, props.codesPerNumberHour(), Duration.ofMinutes(60), now));
        wait = Math.max(wait, waitFor(mobileDay, props.codesPerNumberDay(), Duration.ofHours(24), now));
        wait = Math.max(wait, waitFor(addressHour, props.codesPerAddressHour(), Duration.ofMinutes(60), now));
        return wait;
    }

    /** Seconds until the oldest row that counts has left the window, so that one more request fits. 0 = no limit hit. */
    private static long waitFor(List<Instant> times, int limit, Duration window, Instant now) {
        if (times.size() < limit) {
            return 0;
        }
        return seconds(Duration.between(now, times.get(times.size() - limit).plus(window)));
    }

    private static long seconds(Duration d) {
        long s = (d.toMillis() + 999) / 1000;
        return Math.max(0, s);
    }

    private String codeHash(UUID id, String code) {
        return hasher.hash("code:" + id + ":" + code);
    }

    /** E-1: a failure is logged without the number and the code; the person sees the normal screen. */
    private void sendQuietly(MobileNumber mobile, String code) {
        try {
            LoginCodeSender available = sender.getIfAvailable();
            if (available == null) {
                // AC-8.3: LoginCodeSenderGuard stops strict starts; here it is treated like a failed sending (E-1)
                log.warn("A login code could not be sent (no sender)");
                return;
            }
            available.send(mobile, code);
        } catch (RuntimeException e) {
            log.warn("A login code could not be sent ({})", e.getClass().getSimpleName());
        }
    }
}
