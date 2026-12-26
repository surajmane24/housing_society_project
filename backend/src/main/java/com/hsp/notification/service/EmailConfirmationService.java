package com.hsp.notification.service;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.dto.EmailCodeRequested;
import com.hsp.notification.dto.EmailConfirmed;
import com.hsp.notification.email.MailBudget;
import com.hsp.notification.entity.EmailConfirmation;
import com.hsp.notification.repository.EmailConfirmationRepository;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-6, design 5.11 (N8, N9): a person confirms his e-mail address with a 6-digit code sent to it. The code and the address are stored only
 * as keyed MACs ({@link HmacHasher}, D-17, AC-6.6); the code itself exists in memory and in the e-mail only (a secret Value, never stored,
 * never logged, never audited). Valid 15 minutes; 5 wrong tries kill it (AC-6.3); at most 3 codes per person per hour (AC-6.4) and 3 per target address (F-025 AC-2.5); asking
 * again replaces the open codes; a changed address makes the code worthless (AC-6.5). Nothing is unique on the address (AC-6.7).
 */
@Service
public class EmailConfirmationService {

    static final Duration VALID_FOR = Duration.ofMinutes(15);
    static final int MAX_WRONG_TRIES = 5;
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final NotificationContacts contacts;
    private final EmailConfirmationRepository rows;
    private final HmacHasher hasher;
    private final AdvisoryLock locks;
    private final NotificationService notifications;
    private final MailBudget budget;
    private final AuditLog audit;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final int codesPerHour;

    public EmailConfirmationService(NotificationContacts contacts, EmailConfirmationRepository rows, HmacHasher hasher, AdvisoryLock locks,
            NotificationService notifications, MailBudget budget, AuditLog audit, Clock clock, PlatformTransactionManager transactions,
            @org.springframework.beans.factory.annotation.Value("${hsp.notification.limits.email-codes-per-hour:3}") int codesPerHour) {
        this.contacts = contacts;
        this.rows = rows;
        this.hasher = hasher;
        this.locks = locks;
        this.notifications = notifications;
        this.budget = budget;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
        this.codesPerHour = Math.max(1, codesPerHour);
    }

    /** N8: makes a code for the address in the caller's profile and sends it. */
    public EmailCodeRequested requestCode(CurrentUser user) {
        return tx.execute(status -> {
            UUID member = user.memberId();
            locks.lock("notify-member:" + member);
            ContactFacts facts = contacts.contacts(List.of(member)).get(member);
            if (facts == null || facts.email() == null || facts.email().isBlank()) {
                throw new HspException(ErrorCode.EMAIL_MISSING, "No e-mail address to confirm");
            }
            if (facts.emailConfirmed()) {
                throw new HspException(ErrorCode.EMAIL_ALREADY_CONFIRMED, "The e-mail address is already confirmed");
            }
            Instant now = clock.instant();
            List<EmailConfirmation> recent = rows.findByMemberIdAndCreatedAtAfterOrderByCreatedAtAsc(member, now.minus(WINDOW));
            if (recent.size() >= codesPerHour) {
                throw tooManyCodes(now, recent.get(recent.size() - codesPerHour).getCreatedAt().plus(WINDOW));
            }
            // F-025 AC-2.5 (B-045): a mailbox gets few codes an hour, whoever types its address; the answer is the same as for the own limit
            String addressHash = addressHash(facts.email());
            budget.takeForAddress(MailBudget.Purpose.PROOF, addressHash).ifPresent(retryAt -> {
                throw tooManyCodes(now, retryAt);
            });
            List<EmailConfirmation> open = rows.findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(member);
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            EmailConfirmation row = rows.saveAndFlush(new EmailConfirmation(member, facts.personId(), addressHash,
                    "0".repeat(64), now.plus(VALID_FOR)));
            row.setCodeHash(codeHash(row.getId(), code));
            open.forEach(old -> old.markUsed(now)); // asking again replaces the codes that were still open
            notifications.requestNow(NotificationRequest.of(F010NotificationTypes.EMAIL_CONFIRMATION_CODE).key("confirmation:" + row.getId())
                    .recipients(RecipientRule.persons(member)).value("code", Value.secret(code)).requestedBy(member).build());
            return new EmailCodeRequested(row.getValidUntil());
        });
    }

    private static HspException tooManyCodes(Instant now, Instant retryAt) {
        return new HspException(ErrorCode.RATE_LIMITED, "Too many e-mail codes")
                .with("retryAt", retryAt.toString())
                .with("retryAfterSeconds", Math.max(1, Duration.between(now, retryAt).toSeconds()));
    }

    private record Checked(ErrorCode error, int triesLeft) {}

    /** N9: checks the code of the newest open request; a wrong try is counted and kept even though the answer is an error. */
    public EmailConfirmed verify(CurrentUser user, String code) {
        Checked result = tx.execute(status -> check(user, code));
        if (result == null || result.error == null) {
            return new EmailConfirmed(true);
        }
        HspException e = new HspException(result.error, "E-mail code refused");
        if (result.error == ErrorCode.EMAIL_CODE_WRONG) {
            e.with("triesLeft", result.triesLeft);
        }
        throw e;
    }

    private Checked check(CurrentUser user, String code) {
        UUID member = user.memberId();
        locks.lock("notify-member:" + member);
        Instant now = clock.instant();
        ContactFacts facts = contacts.contacts(List.of(member)).get(member);
        EmailConfirmation row = rows.findByMemberIdAndUsedAtIsNullOrderByCreatedAtDesc(member).stream().findFirst().orElse(null);
        if (facts == null || facts.email() == null || facts.email().isBlank() || row == null || !row.getValidUntil().isAfter(now)
                || row.getWrongTries() >= MAX_WRONG_TRIES) {
            return new Checked(ErrorCode.EMAIL_CODE_NOT_VALID, 0);
        }
        // AC-6.5: the address was changed after the code was sent, so the code is worth nothing
        if (!HmacHasher.constantTimeEquals(row.getAddressHash(), addressHash(facts.email()))) {
            return new Checked(ErrorCode.EMAIL_CODE_NOT_VALID, 0);
        }
        if (!HmacHasher.constantTimeEquals(row.getCodeHash(), codeHash(row.getId(), code))) {
            row.addWrongTry();
            return new Checked(ErrorCode.EMAIL_CODE_WRONG, MAX_WRONG_TRIES - row.getWrongTries());
        }
        row.markUsed(now);
        contacts.confirmEmail(member, now);
        audit.record(AuditAction.EMAIL_CONFIRMED, user.societyId(), new AuditLog.Target("member", member), Map.of());
        return new Checked(null, 0);
    }

    private String addressHash(String address) {
        return hasher.hash("email:" + address.strip().toLowerCase(Locale.ROOT));
    }

    private String codeHash(UUID id, String code) {
        return hasher.hash("emailcode:" + id + ":" + code);
    }
}
