package com.hsp.notification.service;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MailNaming;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.AddressProofs;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.email.MailBudget;
import com.hsp.notification.entity.EmailConfirmation;
import com.hsp.notification.repository.EmailConfirmationRepository;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place that makes and checks a code for an address (F-025 design 5.6), taken out of {@link EmailConfirmationService} of F-010. Everything of
 * one member runs under the lock {@code notify-member:<id>}; after it only the lock of the mailbox is taken (design 7.3). The code and the address
 * are stored only as keyed MACs.
 */
@Service
public class DefaultAddressProofs implements AddressProofs {

    static final Duration VALID_FOR = Duration.ofMinutes(15);
    static final int MAX_WRONG_TRIES = 5;
    private static final Duration WINDOW = Duration.ofHours(1);
    /** The longest life of a change: a code, then the proof made with it, then the code for the new address asked for with that proof (B-092). */
    private static final Duration CHANGE_KEPT = VALID_FOR.multipliedBy(3);
    static final String NO_ADDRESS = "0".repeat(64);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final NotificationContacts contacts;
    private final EmailConfirmationRepository rows;
    private final HmacHasher hasher;
    private final AdvisoryLock locks;
    private final NotificationService notifications;
    private final SocietyService societies;
    private final MailBudget budget;
    private final Clock clock;
    private final int codesPerHour;

    public DefaultAddressProofs(NotificationContacts contacts, EmailConfirmationRepository rows, HmacHasher hasher, AdvisoryLock locks,
            NotificationService notifications, SocietyService societies, MailBudget budget, Clock clock,
            @org.springframework.beans.factory.annotation.Value("${hsp.notification.limits.email-codes-per-hour:3}") int codesPerHour) {
        this.contacts = contacts;
        this.rows = rows;
        this.hasher = hasher;
        this.locks = locks;
        this.notifications = notifications;
        this.societies = societies;
        this.budget = budget;
        this.clock = clock;
        this.codesPerHour = Math.max(1, codesPerHour);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Issued issue(Purpose purpose, UUID memberId, UUID sessionId, EmailAddress target, String baseHash) {
        if (purpose == Purpose.CONFIRM || sessionId == null || baseHash == null) {
            throw new IllegalArgumentException("A code of a change needs its purpose, its session and the address of today");
        }
        lock(memberId);
        ContactFacts facts = contacts.contacts(List.of(memberId)).get(memberId);
        if (facts == null) {
            throw new NotFoundException("Member of the proof not found");
        }
        return new Issued(create(purpose, facts, sessionId, hasher.hash(target.hashKey()), baseHash, target));
    }

    /** For {@link EmailConfirmationService}: a code for the address in the profile, under the lock of the member. */
    Instant createConfirmation(ContactFacts facts) {
        return create(Purpose.CONFIRM, facts, null, addressHash(facts.email()), null, null);
    }

    private Instant create(Purpose purpose, ContactFacts facts, UUID sessionId, String addressHash, String baseHash, EmailAddress target) {
        UUID member = facts.memberId();
        Instant now = clock.instant();
        List<EmailConfirmation> recent = rows.findByMemberIdAndPurposeAndCreatedAtAfterOrderByCreatedAtAsc(member, purpose, now.minus(WINDOW));
        if (recent.size() >= codesPerHour) {
            throw tooManyCodes(now, recent.get(recent.size() - codesPerHour).getCreatedAt().plus(WINDOW));
        }
        // F-025 AC-2.5 (B-045): a mailbox gets few codes an hour, whoever types its address; the answer is the same as for the own limit
        budget.takeForAddress(MailBudget.Purpose.PROOF, addressHash).ifPresent(retryAt -> {
            throw tooManyCodes(now, retryAt);
        });
        if (purpose != Purpose.CONFIRM) {
            // B-091: a code that could not be mailed would let the person wait for nothing. The refusal rolls everything back, also this start
            budget.takeInRequest(MailClass.ACCOUNT, SocietyContext.require()).ifPresent(retryAt -> {
                throw waitUntil(now, retryAt, "No place for an account mail today").with("limit", "account-mail").withDetail("error.RATE_LIMITED.account-mail");
            });
        }
        List<EmailConfirmation> open = open(purpose, member, sessionId);
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        EmailConfirmation row = rows.saveAndFlush(new EmailConfirmation(member, facts.personId(), purpose, sessionId, addressHash, baseHash, NO_ADDRESS,
                now.plus(VALID_FOR)));
        row.setCodeHash(codeHash(row, code));
        open.forEach(old -> old.markUsed(now)); // asking again replaces the codes that were still open
        NotificationRequest.Builder mail = NotificationRequest.of(purpose.notificationType()).key("confirmation:" + row.getId())
                .recipients(RecipientRule.persons(member)).value("code", Value.secret(code)).requestedBy(member);
        if (purpose != Purpose.CONFIRM) {
            // to the address of the row, also for the one of today: it could be changed between here and the sending
            if (MailNaming.mayName(target, facts.email(), facts.emailConfirmed())) {
                mail.value("name", Value.text(facts.name()));
            } else {
                mail.unnamed();
            }
            mail.value("society", Value.text(societies.nameOf(SocietyContext.require()))).toAddress(target);
        }
        notifications.requestNow(mail.build());
        return row.getValidUntil();
    }

    @Override
    @Transactional
    public Check check(Purpose purpose, UUID memberId, UUID sessionId, String code, EmailAddress target) {
        if (purpose == Purpose.CONFIRM || sessionId == null) {
            throw new IllegalArgumentException("A code of a change needs its session");
        }
        lock(memberId);
        return checkLocked(purpose, memberId, sessionId, code, hasher.hash(target.hashKey()));
    }

    /** The caller holds the lock of the member. */
    Check checkLocked(Purpose purpose, UUID memberId, UUID sessionId, String code, String addressHash) {
        Instant now = clock.instant();
        EmailConfirmation row = open(purpose, memberId, sessionId).stream().findFirst().orElse(null);
        // the address of the row is another one: it was changed after the code was sent, or another one was typed (AC-6.5)
        if (row == null || !usable(row, now) || !HmacHasher.constantTimeEquals(row.getAddressHash(), addressHash)) {
            return new Check.NotValid();
        }
        if (!HmacHasher.constantTimeEquals(row.getCodeHash(), codeHash(row, code))) {
            row.addWrongTry();
            return new Check.Wrong(MAX_WRONG_TRIES - row.getWrongTries());
        }
        if (purpose == Purpose.CHANGE_CURRENT) {
            row.markProved(now); // not used yet: a new address can be named for 15 minutes (AC-8.7)
        } else {
            row.markUsed(now);
        }
        return new Check.Proved();
    }

    @Override
    @Transactional(readOnly = true)
    public ChangeState changeState(UUID memberId, UUID sessionId) {
        Instant now = clock.instant();
        Instant currentCode = null;
        Instant proof = null;
        boolean proofOpen = false;
        Instant newCode = null;
        String base = null;
        for (EmailConfirmation row : rows.findByMemberIdAndSessionIdAndCreatedAtAfterOrderByCreatedAtDesc(memberId, sessionId, now.minus(CHANGE_KEPT))) {
            if (base == null) {
                base = row.getBaseHash();
            }
            if (row.getUsedAt() != null) {
                continue;
            }
            if (row.getProvedAt() != null) {
                proofOpen = true;
                Instant until = row.getProvedAt().plus(VALID_FOR);
                proof = until.isAfter(now) ? until : proof;
            } else if (usable(row, now)) {
                if (row.getPurpose() == Purpose.CHANGE_CURRENT) {
                    currentCode = row.getValidUntil();
                } else {
                    newCode = row.getValidUntil();
                }
            }
        }
        return new ChangeState(currentCode, proof, proofOpen, newCode, base);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancel(UUID memberId, UUID sessionId) {
        lock(memberId);
        Instant now = clock.instant();
        rows.findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(memberId).stream().filter(r -> sessionId.equals(r.getSessionId())).forEach(r -> r.markUsed(now));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelOpen(UUID memberId) {
        lock(memberId);
        Instant now = clock.instant();
        rows.findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(memberId).forEach(r -> r.markUsed(now));
    }

    @Override
    public String addressHash(String storedAddress) {
        return storedAddress == null || storedAddress.isBlank() ? NO_ADDRESS : hasher.hash(EmailAddress.hashKey(storedAddress));
    }

    void lock(UUID memberId) {
        locks.lock("notify-member:" + memberId);
    }

    /** The rows of the purpose (for a change: of this session) whose code was not used, replaced or cancelled, newest first. */
    private List<EmailConfirmation> open(Purpose purpose, UUID member, UUID sessionId) {
        return rows.findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(member).stream()
                .filter(r -> r.getPurpose() == purpose && java.util.Objects.equals(r.getSessionId(), sessionId)).toList();
    }

    private static boolean usable(EmailConfirmation row, Instant now) {
        return row.getProvedAt() == null && row.getValidUntil().isAfter(now) && row.getWrongTries() < MAX_WRONG_TRIES;
    }

    /** The purpose is part of what is hashed; {@code CONFIRM} as in F-010, so the codes that were open at the update still work (design 7.4). */
    private String codeHash(EmailConfirmation row, String code) {
        String domain = row.getPurpose() == Purpose.CONFIRM ? "emailcode:" : "emailcode:" + row.getPurpose() + ":";
        return hasher.hash(domain + row.getId() + ":" + code);
    }

    private static HspException tooManyCodes(Instant now, Instant retryAt) {
        return waitUntil(now, retryAt, "Too many e-mail codes");
    }

    private static HspException waitUntil(Instant now, Instant retryAt, String logMessage) {
        return new HspException(ErrorCode.RATE_LIMITED, logMessage)
                .with("retryAt", retryAt.toString())
                .with("retryAfterSeconds", Math.max(1, Duration.between(now, retryAt).toSeconds()));
    }
}
