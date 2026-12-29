package com.hsp.account.service;

import com.hsp.account.dto.EmailChangeState;
import com.hsp.account.dto.EmailChangeState.Step;
import com.hsp.account.service.AddressChanges.Actor;
import com.hsp.account.service.AddressChanges.Path;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.api.AddressProofs;
import com.hsp.notification.api.AddressProofs.ChangeState;
import com.hsp.notification.api.AddressProofs.Check;
import com.hsp.notification.api.AddressProofs.Purpose;
import com.hsp.people.dto.MeDto;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.LoginAddresses.Facts;
import com.hsp.people.service.ProfileService;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A person changes the address his login codes go to (F-025 US-8, BR-7): first a code from the mailbox he has, then one from the mailbox he wants,
 * both in the same session. Whoever holds an open session but not the mailbox gets no further than step one. Only a person without an address needs
 * the new mailbox alone. Every step asks again whether the address is still the one the change began with; if not, somebody else won (AC-8.12).
 * Not transactional as a whole: a wrong code is counted although the answer is an error.
 */
@Service
public class LoginEmailChangeService {

    private final LoginAddresses addresses;
    private final AddressProofs proofs;
    private final AddressChanges changes;
    private final ActionLimiter limiter;
    private final ProfileService profiles;
    private final TransactionTemplate tx;
    private final ActionLimit starts;

    public LoginEmailChangeService(LoginAddresses addresses, AddressProofs proofs, AddressChanges changes, ActionLimiter limiter, ProfileService profiles,
            PlatformTransactionManager transactions, @Value("${hsp.account.email-changes-per-day:3}") int startsPerDay) {
        this.addresses = addresses;
        this.proofs = proofs;
        this.changes = changes;
        this.limiter = limiter;
        this.profiles = profiles;
        this.tx = new TransactionTemplate(transactions);
        this.starts = new ActionLimit("EMAIL_CHANGE", "EMAIL_CHANGE", "EMAIL_CHANGE_NOTED", AuditAction.EMAIL_CHANGE_LIMIT_REACHED, startsPerDay,
                Duration.ofHours(24));
    }

    public EmailChangeState state(CurrentUser user) {
        return tx.execute(status -> stateOf(own(user), proofs.changeState(user.memberId(), user.sessionId())));
    }

    /** Begins, or begins again: what this session had proved is gone, and a code goes to the current address (AC-8.2). 3 times in 24 hours (AC-8.9). */
    public EmailChangeState start(CurrentUser user) {
        tx.executeWithoutResult(status -> {
            proofs.cancel(user.memberId(), user.sessionId());
            limiter.take(user.societyId(), user.memberId(), starts);
            Facts me = own(user);
            if (me.email() != null) {
                proofs.issue(Purpose.CHANGE_CURRENT, user.memberId(), user.sessionId(), current(me), proofs.addressHash(me.email()));
            }
        });
        return state(user);
    }

    /** Step 1: the code from the mailbox he has. The proof belongs to this session; a new address can be named for 15 minutes (AC-8.7). */
    public EmailChangeState proveCurrent(CurrentUser user, String code) {
        Facts me = own(user);
        if (me.email() == null) {
            throw new HspException(ErrorCode.EMAIL_CODE_NOT_VALID, "There is no address to prove");
        }
        requireSameAddress(me, proofs.changeState(user.memberId(), user.sessionId()));
        require(proofs.check(Purpose.CHANGE_CURRENT, user.memberId(), user.sessionId(), code, current(me)));
        return state(user);
    }

    /** Step 2: a code goes to the new address. Whether he may have it is said only after he proved it (AC-8.10): the answer here never depends on others. */
    public EmailChangeState newAddress(CurrentUser user, String email) {
        EmailAddress address = EmailAddress.of(email);
        tx.executeWithoutResult(status -> {
            Facts me = own(user);
            requireProof(me, proofs.changeState(user.memberId(), user.sessionId()));
            changes.refuseUnchanged(me, address);
            proofs.issue(Purpose.CHANGE_NEW, user.memberId(), user.sessionId(), address, proofs.addressHash(me.email()));
        });
        return state(user);
    }

    /**
     * Step 3: the code from the new mailbox. Everything is checked again under the locks before the address is replaced. A code that the screen and the mail
     * still call valid is never refused because the proof of step 1 is older than 15 minutes meanwhile (B-092, AC-8.7).
     */
    public MeDto finish(CurrentUser user, String email, String code) {
        EmailAddress address = EmailAddress.of(email);
        Facts before = own(user);
        ChangeState state = proofs.changeState(user.memberId(), user.sessionId());
        requireOpenProof(before, state);
        if (before.email() != null && state.proofValidUntil() == null && state.newCodeValidUntil() == null) {
            throw notProved(); // neither the proof nor a code that was asked for with it counts any more
        }
        Check check;
        try {
            check = changes.underLocks(before.mobile(), () -> {
                Facts me = own(user);
                AddressChanges.requireSameNumber(me, before.mobile());
                requireSameAddress(me, proofs.changeState(user.memberId(), user.sessionId())); // before the code: another change that won has cancelled it (AC-8.12)
                Check c = checkNew(user, address, code);
                if (!(c instanceof Check.Proved)) {
                    return c; // not thrown here: a wrong try stays counted
                }
                requireOpenProof(me, proofs.changeState(user.memberId(), user.sessionId())); // the code is used up now, so no time is asked here
                changes.apply(me, address, new Actor(Path.SELF, user.memberId(), user.sessionId()));
                return c;
            });
        } catch (HspException e) {
            if (SocietyWaits.isRefusal(e)) {
                throw e; // B-120: the code was not looked at; the next press brings the same one
            }
            if (AddressChanges.noPlace(e)) {
                changes.endForNoPlace(e, user.memberId(), user.sessionId()); // B-121: the whole change, not only its code
            } else {
                checkNew(user, address, code); // the code is used up by every other refusal
                changes.recordRefusal(e, user.memberId(), Path.SELF);
            }
            throw e;
        }
        require(check);
        return profiles.me(user);
    }

    private Check checkNew(CurrentUser user, EmailAddress address, String code) {
        return proofs.check(Purpose.CHANGE_NEW, user.memberId(), user.sessionId(), code, address);
    }

    public void cancel(CurrentUser user) {
        tx.executeWithoutResult(status -> proofs.cancel(user.memberId(), user.sessionId()));
    }

    private Facts own(CurrentUser user) {
        return addresses.facts(user.memberId()).filter(f -> f.status() != MemberStatus.DEACTIVATED)
                .orElseThrow(() -> new ForbiddenException("The person of the session has no access any more"));
    }

    /** A stored text from before F-025 that is no address gets no code, so it cannot be proved: the Society Admin corrects it. */
    private static EmailAddress current(Facts me) {
        return EmailAddress.parse(me.email()).orElseThrow(LoginEmailChangeService::notProved);
    }

    /** AC-8.12: another address than at the beginning of this change. */
    private void requireSameAddress(Facts me, ChangeState state) {
        if (state.baseHash() != null && !state.baseHash().equals(proofs.addressHash(me.email()))) {
            throw AddressChanges.changedMeanwhile();
        }
    }

    private void requireProof(Facts me, ChangeState state) {
        requireSameAddress(me, state);
        if (me.email() != null && state.proofValidUntil() == null) {
            throw notProved();
        }
    }

    private void requireOpenProof(Facts me, ChangeState state) {
        requireSameAddress(me, state);
        if (me.email() != null && !state.proofOpen()) {
            throw notProved();
        }
    }

    private static HspException notProved() {
        return new HspException(ErrorCode.EMAIL_CHANGE_NOT_PROVED, "The current address was not proved in this session");
    }

    private static void require(Check check) {
        if (check instanceof Check.Wrong wrong) {
            throw new HspException(ErrorCode.EMAIL_CODE_WRONG, "Code of an address change refused").with("triesLeft", wrong.triesLeft());
        }
        if (check instanceof Check.NotValid) {
            throw new HspException(ErrorCode.EMAIL_CODE_NOT_VALID, "Code of an address change refused");
        }
    }

    private EmailChangeState stateOf(Facts me, ChangeState s) {
        boolean hasAddress = me.email() != null;
        if (s.baseHash() != null && !s.baseHash().equals(proofs.addressHash(me.email()))) {
            s = new ChangeState(null, null, false, null, null); // the address was changed meanwhile: nothing of this change counts
        }
        boolean mayEnterNew = !hasAddress || s.proofValidUntil() != null || s.proofOpen() && s.newCodeValidUntil() != null;
        Step step = mayEnterNew ? s.newCodeValidUntil() != null ? Step.PROVE_NEW : Step.ENTER_NEW
                : s.currentCodeValidUntil() != null ? Step.PROVE_CURRENT : Step.NONE;
        return new EmailChangeState(step, hasAddress, s.currentCodeValidUntil(), s.proofValidUntil(), s.newCodeValidUntil());
    }
}
