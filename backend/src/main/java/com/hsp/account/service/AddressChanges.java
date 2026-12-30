package com.hsp.account.service;

import com.hsp.auth.service.LoginGuard;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.AddressProofs;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.LoginAddresses.Facts;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * What every change of a login address has in common, whoever makes it (F-025 design 5.8): the locks and their order, the sharing rules, and what
 * follows: codes and sessions end, both mailboxes and the committee are told, the record is written.
 */
@Component
class AddressChanges {

    /** By which path an address was changed (AC-14.6); in the audit rows. */
    enum Path {
        SELF, ADMIN, OPERATOR
    }

    /** Who changes it: a member, or null for the operator, and the session that stays open, or null for none. */
    record Actor(Path path, UUID memberId, UUID keepSession) {}

    /** The refusals that are recorded (AC-14.6): the rules of who may have which address. A typing mistake or an old version is not one. */
    private static final Set<ErrorCode> RECORDED = Set.of(ErrorCode.EMAIL_SHARE_LIMIT, ErrorCode.EMAIL_COMMITTEE_SHARED, ErrorCode.OWN_ACCESS);

    private final LoginAddresses addresses;
    private final LoginGuard logins;
    private final SocietyService societies;
    private final AddressProofs proofs;
    private final AddressChangeMessages messages;
    private final AuditLog audit;
    private final Clock clock;
    private final TransactionTemplate tx;

    AddressChanges(LoginAddresses addresses, LoginGuard logins, SocietyService societies, AddressProofs proofs, AddressChangeMessages messages,
            AuditLog audit, Clock clock, PlatformTransactionManager transactions) {
        this.addresses = addresses;
        this.logins = logins;
        this.societies = societies;
        this.proofs = proofs;
        this.messages = messages;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    /**
     * Runs a change in one transaction, under the locks in their fixed order (design 7.3): the logins of the number first, then the society. The
     * caller read the number in an earlier transaction, so what {@code work} reads is what is true now.
     */
    <T> T underLocks(MobileNumber mobile, Supplier<T> work) {
        return tx.execute(status -> {
            logins.lock(mobile);
            societies.lock(SocietyContext.require());
            return work.get();
        });
    }

    /** The number is the one that was locked. Otherwise a login with the new number could run beside the change. */
    static void requireSameNumber(Facts now, MobileNumber locked) {
        if (!now.mobile().equals(locked)) {
            throw changedMeanwhile();
        }
    }

    static HspException changedMeanwhile() {
        return new HspException(ErrorCode.CONCURRENT_MODIFICATION, "The person was changed meanwhile");
    }

    void refuseUnchanged(Facts person, EmailAddress address) {
        if (address.normalised().equals(EmailAddress.normalise(person.email()))) {
            throw new HspException(ErrorCode.EMAIL_UNCHANGED, "The new address is the old one");
        }
    }

    /** Takes the place of the message to the former mailbox, checks the sharing rules, saves the address and does everything that has to follow. Inside {@link #underLocks}. Returns the key of the messages. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String apply(Facts person, EmailAddress address, Actor actor) {
        // B-113: first, so that a refusal for a missing place says nothing about the new address
        Instant sendOldAfter = messages.bookPlace(person, actor.path());
        addresses.check(address, person.personId(), person.roles(), "email");
        Instant now = clock.instant();
        boolean proved = actor.path() == Path.SELF;
        addresses.replace(person.memberId(), address, proved ? now : null);
        proofs.cancelOpen(person.memberId());
        logins.afterAddressChange(person.personId(), person.mobile(), actor.keepSession(), actor.path() != Path.SELF);
        UUID change = record(person, address, actor.path(), proved);
        return messages.addressChanged(person, address, actor, now, change, sendOldAfter);
    }

    private UUID record(Facts person, EmailAddress address, Path path, boolean proved) {
        UUID society = SocietyContext.require();
        AuditLog.Target target = new AuditLog.Target("member", person.memberId());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("path", path.name());
        if (person.email() != null) {
            detail.put("oldHash", proofs.addressHash(person.email()));
        }
        detail.put("newHash", proofs.addressHash(address.value()));
        detail.put("confirmed", proved);
        UUID change = audit.record(person.email() == null ? AuditAction.EMAIL_SET : AuditAction.EMAIL_CHANGED, society, target, detail);
        if (proved) {
            audit.record(AuditAction.EMAIL_CONFIRMED, society, target, Map.of("path", "change"));
        }
        return change;
    }

    /** B-113: the message to the former mailbox has no place on three days, so nothing was changed. */
    static boolean noPlace(HspException refusal) {
        return refusal.code() == ErrorCode.RATE_LIMITED && "account-mail".equals(refusal.properties().get("limit"));
    }

    /** After the transaction of the change was rolled back: the refusal is recorded when it is one of the rules. */
    void recordRefusal(HspException refusal, UUID memberId, Path path) {
        if (RECORDED.contains(refusal.code()) || noPlace(refusal)) {
            tx.executeWithoutResult(status -> record(refusal, memberId, path));
        }
    }

    /**
     * B-121: an own change without a place ends in the transaction that writes its record. So the same code is refused next, a new start is needed, and a day has no
     * more of these records than starts; of two requests at the same moment only the one that ended the change writes one.
     */
    void endForNoPlace(HspException refusal, UUID memberId, UUID session) {
        tx.executeWithoutResult(status -> {
            if (proofs.cancel(memberId, session)) {
                record(refusal, memberId, Path.SELF);
            }
        });
    }

    private void record(HspException refusal, UUID memberId, Path path) {
        audit.record(AuditAction.EMAIL_CHANGE_REFUSED, SocietyContext.require(), new AuditLog.Target("member", memberId),
                Map.of("path", path.name(), "reason", refusal.code().name()));
    }
}
