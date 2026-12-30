package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.dto.OtpResponse;
import com.hsp.auth.service.LoginCodeResolver.Pending;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.auth.store.LoginCodeStore.Asked;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.Access;
import com.hsp.people.store.AccessDirectory.LoginAccess;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Login codes (BR-5, BR-6, BR-7; F-002 design 5.3, F-025 design 5.4). A request does the same for EVERY valid number: it counts keyed hashes,
 * stores a row that cannot be used yet, and answers. Nothing that depends on the number runs before the answer: who the person is, his address
 * and the mail limits are looked at afterwards, on another thread ({@link LoginCodeDispatcher}), which then arms the row.
 *
 * <p>Neither method throws inside its transaction after it has changed something: that would undo the attempt counter
 * (trap 1). The check returns an outcome and the controller turns it into an error.
 */
@Service
public class LoginCodeService {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** What a check of a code gave. */
    public sealed interface LoginOutcome {
        /** {@code deviceMark}: the text this device has to keep ({@link KnownDevices}); null when the access ended at the same moment. */
        record Success(SessionService.IssuedSession session, String deviceMark) implements LoginOutcome {}

        record Incorrect(int triesLeft) implements LoginOutcome {}

        record NotValid() implements LoginOutcome {}

        /** The address has used up its wrong codes: refused, also a right code; no try is used (BR-6, design 14.3). */
        record TooManyWrongCodes(long retryAfterSeconds) implements LoginOutcome {}
    }

    private final LoginCodeStore store;
    private final AccessDirectory directory;
    private final SessionService sessions;
    private final AdvisoryLock locks;
    private final AuditLog audit;
    private final HmacHasher hasher;
    private final HspAuthProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final LoginCodeDispatcher dispatcher;
    private final WrongCodeWatch watch;
    private final KnownDevices devices;
    private final OperatorPasses passes;

    public LoginCodeService(LoginCodeStore store, AccessDirectory directory, SessionService sessions, AdvisoryLock locks,
            AuditLog audit, HmacHasher hasher, HspAuthProperties props, Clock clock, TransactionTemplate tx,
            LoginCodeDispatcher dispatcher, WrongCodeWatch watch, KnownDevices devices, OperatorPasses passes) {
        this.store = store;
        this.directory = directory;
        this.sessions = sessions;
        this.locks = locks;
        this.audit = audit;
        this.hasher = hasher;
        this.props = props;
        this.clock = clock;
        this.tx = tx;
        this.dispatcher = dispatcher;
        this.watch = watch;
        this.devices = devices;
        this.passes = passes;
    }

    /**
     * Asks for a code. 429 when a limit of BR-6 is hit; nothing is stored then.
     *
     * @param deviceMark the marks of the device as one text, or null; they only matter when the limits of the number are used up (AC-12.3)
     */
    public OtpResponse requestCode(MobileNumber mobile, String remoteAddress, String deviceMark) {
        String mobileHash = hasher.mobileHash(mobile);
        String addressHash = hasher.networkHash(remoteAddress);
        Pending pending = tx.execute(status -> {
            // Always this order: first the number, then the address (two requests cannot wait for each other)
            locks.lock(LoginGuard.lockKey(mobileHash));
            locks.lock("otp-address:" + addressHash);
            Instant now = clock.instant();
            // Too many wrong codes from this address: no code is sent that could not be used (design 14.3 rule 3)
            long wrongCodeWait = wrongCodeWait(addressHash, now);
            if (wrongCodeWait > 0) {
                throw new HspException(ErrorCode.TOO_MANY_WRONG_CODES, "Wrong-code limit reached").with("retryAfterSeconds", wrongCodeWait);
            }
            // Known: by a mark of the device, or because the operator opened the number for this address. Both look-ups always run (AC-B089.6)
            boolean knownDevice = devices.isKnown(deviceMark, mobileHash, now);
            boolean opened = passes.isOpen(mobileHash, addressHash, now);
            boolean known = knownDevice || opened;
            Turn turn = turn(mobileHash, addressHash, known, now);
            if (turn.seconds() > 0) {
                throw new HspException(ErrorCode.RATE_LIMITED, "Limit reached").with("retryAfterSeconds", turn.seconds());
            }
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            UUID id = UUID.randomUUID();
            store.insert(id, mobileHash, addressHash, codeHash(id, code), now, now.plus(props.codeTtl()), turn.reserve());
            return new Pending(id, mobile, code, known);
        });
        if (pending == null) {
            throw new IllegalStateException("The transaction template returned nothing");
        }
        dispatcher.resolve(pending);
        return new OtpResponse(pending.codeRequestId(), mobile.masked(), props.codeTtl().toSeconds(), props.resendAfter().toSeconds());
    }

    /**
     * Checks the code of one request. The id selects the row (with the number), so a newer code of the same number does
     * not matter and a typed code is compared with this one code only. No row for id and number: not valid, no try used.
     * Never throws for a wrong code; see the class text.
     *
     * <p>The code is bound to the address it was mailed to (AC-3.4): when the person has another address now, it is not valid any more. A login
     * with it proves the mailbox, so the address is confirmed (AC-5.2). The lock of the number comes first, as in a request and in a change of the
     * address (design 7.3), so no session can slip through between "address changed" and "sessions ended".
     *
     * @param deviceMark the marks the device has already, as one text, or null. They prove nothing here; a known one is kept instead of making another
     */
    public LoginOutcome login(UUID codeRequestId, MobileNumber mobile, String code, ClientType client, String remoteAddress, String deviceMark) {
        String mobileHash = hasher.mobileHash(mobile);
        String addressHash = hasher.networkHash(remoteAddress);
        LoginOutcome outcome = tx.execute(status -> {
            locks.lock(LoginGuard.lockKey(mobileHash));
            Instant now = clock.instant();
            Optional<LoginCodeStore.Row> locked = store.lockByIdAndMobile(codeRequestId, mobileHash);
            if (locked.isEmpty()) {
                return new LoginOutcome.NotValid();
            }
            LoginCodeStore.Row row = locked.get();
            if (row.usedAt() != null || !row.expiresAt().isAfter(now) || row.attempts() >= props.codeMaxTries()) {
                return new LoginOutcome.NotValid();
            }
            // The code can still be used. Lock order: number, code row, network address, as in requestCode (trap 5).
            locks.lock("otp-address:" + addressHash);
            long wrongCodeWait = wrongCodeWait(addressHash, now);
            if (wrongCodeWait > 0) {
                return new LoginOutcome.TooManyWrongCodes(wrongCodeWait);
            }
            boolean match = HmacHasher.constantTimeEquals(row.codeHash(), codeHash(row.id(), code));
            Optional<LoginAccess> person = match && row.deliverable() ? directory.findForLogin(mobile, now) : Optional.empty();
            // Nobody who may log in (never armed, or deactivated since): the same answer as a wrong code of any number (AC-4.5)
            if (person.isEmpty()) {
                store.addAttempt(row.id());
                store.insertFailure(addressHash, now);
                // The address only as the keyed hash: with the key an operator can check a suspected address (design 14.3 rule 5)
                audit.record(AuditAction.LOGIN_FAILED, null, null, Map.of("mobile", mobile.masked(), "addressHash", addressHash), "system");
                return new LoginOutcome.Incorrect(Math.max(0, props.codeMaxTries() - row.attempts() - 1));
            }
            store.markUsed(row.id(), now);
            if (!mailedTo(person.get(), row)) {
                return new LoginOutcome.NotValid();
            }
            Access access = person.get().access();
            SessionService.IssuedSession session = sessions.create(access, client);
            passes.end(mobileHash);
            boolean stillActive = directory.recordLogin(access.memberId());
            audit.record(AuditAction.LOGIN, access.societyId(), new AuditLog.Target("member", access.memberId()),
                    Map.of("client", client.name()), access.personId().toString());
            if (directory.confirmLoginEmail(access.personId(), person.get().email())) {
                audit.record(AuditAction.EMAIL_CONFIRMED, access.societyId(), new AuditLog.Target("member", access.memberId()),
                        Map.of("path", "login"), access.personId().toString());
            }
            return new LoginOutcome.Success(session, stillActive ? devices.issueOrRefresh(deviceMark, mobileHash, access.personId(), client, now) : null);
        });
        if (outcome instanceof LoginOutcome.Incorrect) {
            watch.afterWrongCode();
        }
        return outcome == null ? new LoginOutcome.NotValid() : outcome;
    }

    /** True when the person still has the address this code was mailed to. */
    private boolean mailedTo(LoginAccess person, LoginCodeStore.Row row) {
        return row.mailHash() != null && HmacHasher.constantTimeEquals(row.mailHash(), hasher.hash(EmailAddress.hashKey(person.email())));
    }

    /** Seconds until this address may send wrong codes again; 0 = the limits of BR-6 for wrong codes are not reached. */
    private long wrongCodeWait(String addressHash, Instant now) {
        List<Instant> day = store.failuresSinceForAddress(addressHash, now.minus(Duration.ofHours(24)));
        return waitHourAndDay(day, props.wrongCodesPerAddressHour(), props.wrongCodesPerAddressDay(), now);
    }

    /** Whether the number may have a code now: seconds to wait, 0 = yes; {@code reserve}: yes, but only out of the reserve of the known requests. */
    private record Turn(long seconds, boolean reserve) {}

    /**
     * The limits of BR-6 and F-025 AC-12.1 to 12.3. The pause between two codes and the limit of the network address always hold. When the codes of
     * the number are used up, all of them or those of this network address, a known request may use the reserve of the number:
     * three in 24 hours, over the devices and the passes of the operator together (B-089).
     *
     * <p>B-111 (ADR-006, point 6): what a request that is not known is answered depends only on rows that every number can have. Only a registered number
     * can have a code from the reserve, so such a code does not count for the pause of a request that is not known. A known request waits after every code.
     */
    private Turn turn(String mobileHash, String addressHash, boolean known, Instant now) {
        Instant dayAgo = now.minus(Duration.ofHours(24));
        List<Asked> asked = store.askedSinceForMobile(mobileHash, dayAgo);
        List<Instant> general = asked.stream().filter(a -> !a.reserve()).map(Asked::at).toList();
        List<Instant> reserve = asked.stream().filter(Asked::reserve).map(Asked::at).toList();
        List<Instant> here = store.createdSinceForMobileAndAddress(mobileHash, addressHash, dayAgo);

        List<Instant> before = known ? asked.stream().map(Asked::at).toList() : general;
        long pause = before.isEmpty() ? 0 : seconds(Duration.between(now, before.getLast().plus(props.resendAfter())));
        List<Instant> address = store.createdSinceForAddress(addressHash, now.minus(Duration.ofMinutes(60)));
        long always = Math.max(pause, waitFor(address, props.codesPerAddressHour(), Duration.ofMinutes(60), now));
        long number = Math.max(waitHourAndDay(general, props.codesPerNumberHour(), props.codesPerNumberDay(), now),
                waitHourAndDay(here, props.codesPerNumberAddressHour(), props.codesPerNumberAddressDay(), now));
        if (number == 0 || !known) {
            return new Turn(Math.max(always, number), false);
        }
        long untilReserve = waitFor(reserve, props.deviceReservePerDay(), Duration.ofHours(24), now);
        return new Turn(Math.max(always, Math.min(number, untilReserve)), true);
    }

    private static long waitHourAndDay(List<Instant> day, int mostInAnHour, int mostInADay, Instant now) {
        List<Instant> hour = day.stream().filter(t -> t.isAfter(now.minus(Duration.ofMinutes(60)))).toList();
        return Math.max(waitFor(hour, mostInAnHour, Duration.ofMinutes(60), now), waitFor(day, mostInADay, Duration.ofHours(24), now));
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
}
