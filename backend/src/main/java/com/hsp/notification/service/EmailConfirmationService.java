package com.hsp.notification.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.api.AddressProofs.Check;
import com.hsp.notification.api.AddressProofs.Purpose;
import com.hsp.notification.dto.EmailCodeRequested;
import com.hsp.notification.dto.EmailConfirmed;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-6, design 5.11 (N8, N9): a person confirms his e-mail address with a 6-digit code sent to it. The code itself is made and checked by {@link
 * DefaultAddressProofs} (F-025 D-6), which also serves the change of an address: valid 15 minutes; 5 wrong tries kill it (AC-6.3); at most 3 codes
 * per person per hour (AC-6.4) and 3 per target address (F-025 AC-2.5); asking again replaces the open codes; a changed address makes the code
 * worthless (AC-6.5). Nothing is unique on the address (AC-6.7).
 */
@Service
public class EmailConfirmationService {

    private final NotificationContacts contacts;
    private final DefaultAddressProofs proofs;
    private final AuditLog audit;
    private final Clock clock;
    private final TransactionTemplate tx;

    public EmailConfirmationService(NotificationContacts contacts, DefaultAddressProofs proofs, AuditLog audit, Clock clock,
            PlatformTransactionManager transactions) {
        this.contacts = contacts;
        this.proofs = proofs;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    /** N8: makes a code for the address in the caller's profile and sends it. */
    public EmailCodeRequested requestCode(CurrentUser user) {
        return tx.execute(status -> {
            UUID member = user.memberId();
            proofs.lock(member);
            ContactFacts facts = contacts.contacts(List.of(member)).get(member);
            if (facts == null || facts.email() == null || facts.email().isBlank()) {
                throw new HspException(ErrorCode.EMAIL_MISSING, "No e-mail address to confirm");
            }
            if (facts.emailConfirmed()) {
                throw new HspException(ErrorCode.EMAIL_ALREADY_CONFIRMED, "The e-mail address is already confirmed");
            }
            return new EmailCodeRequested(proofs.createConfirmation(facts));
        });
    }

    /** N9: checks the code of the newest open request; a wrong try is counted and kept even though the answer is an error. */
    public EmailConfirmed verify(CurrentUser user, String code) {
        Check result = tx.execute(status -> check(user, code));
        if (result instanceof Check.Proved) {
            return new EmailConfirmed(true);
        }
        if (result instanceof Check.Wrong wrong) {
            throw new HspException(ErrorCode.EMAIL_CODE_WRONG, "E-mail code refused").with("triesLeft", wrong.triesLeft());
        }
        throw new HspException(ErrorCode.EMAIL_CODE_NOT_VALID, "E-mail code refused");
    }

    private Check check(CurrentUser user, String code) {
        UUID member = user.memberId();
        proofs.lock(member);
        ContactFacts facts = contacts.contacts(List.of(member)).get(member);
        if (facts == null || facts.email() == null || facts.email().isBlank()) {
            return new Check.NotValid();
        }
        Check result = proofs.checkLocked(Purpose.CONFIRM, member, null, code, proofs.addressHash(facts.email()));
        if (result instanceof Check.Proved) {
            contacts.confirmEmail(member, clock.instant());
            audit.record(AuditAction.EMAIL_CONFIRMED, user.societyId(), new AuditLog.Target("member", member), Map.of("path", "code"));
        }
        return result;
    }
}
