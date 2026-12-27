package com.hsp.account.service;

import com.hsp.account.service.AddressChanges.Actor;
import com.hsp.account.service.AddressChanges.Path;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.LoginAddresses.Facts;
import com.hsp.people.service.PeopleAdminLimit;
import com.hsp.people.service.PeopleQueryService;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Somebody else changes the login address of a person: a Society Admin (F-025 US-9) or the platform operator (AC-10.2). Nobody proves the new
 * mailbox, so the address is not confirmed, every session of the person ends and both mailboxes and the committee are told: it can happen, but not
 * unseen.
 */
@Service
public class PersonLoginEmailService {

    private final LoginAddresses addresses;
    private final AddressChanges changes;
    private final ActionLimiter limiter;
    private final PeopleAdminLimit adminLimit;
    private final PeopleQueryService people;

    public PersonLoginEmailService(LoginAddresses addresses, AddressChanges changes, ActionLimiter limiter, PeopleAdminLimit adminLimit, PeopleQueryService people) {
        this.addresses = addresses;
        this.changes = changes;
        this.limiter = limiter;
        this.adminLimit = adminLimit;
        this.people = people;
    }

    /** The caller has the permission; that he is still an active Society Admin is checked again under the lock. */
    public PersonDetails changeByAdmin(CurrentUser caller, UUID id, String email, long version) {
        EmailAddress address = EmailAddress.of(email);
        try {
            refuseOwn(caller, id);
            Facts before = addresses.facts(id).orElseThrow(PersonLoginEmailService::notFound);
            return changes.underLocks(before.mobile(), () -> {
                addresses.facts(caller.memberId()).filter(a -> a.status() == MemberStatus.ACTIVE && a.roles().contains(Role.SOCIETY_ADMIN))
                        .orElseThrow(() -> new ForbiddenException("The caller is no longer an active Society Admin"));
                Facts person = addresses.facts(id).orElseThrow(PersonLoginEmailService::notFound);
                AddressChanges.requireSameNumber(person, before.mobile());
                if (person.version() != version) {
                    throw AddressChanges.changedMeanwhile();
                }
                changes.refuseUnchanged(person, address);
                limiter.take(caller.societyId(), caller.memberId(), adminLimit.limit());
                changes.apply(person, address, new Actor(Path.ADMIN, caller.memberId(), null));
                return people.get(caller, id);
            });
        } catch (HspException e) {
            if (ActionLimiter.refusedBy(e, adminLimit.limit())) {
                limiter.noteRefusal(caller.societyId(), caller.memberId(), adminLimit.limit());
            }
            changes.recordRefusal(e, id, Path.ADMIN);
            throw e;
        }
    }

    /** AC-9.7: a Society Admin changes his own address only like everybody else, with a code from his old mailbox. */
    private static void refuseOwn(CurrentUser caller, UUID id) {
        if (id.equals(caller.memberId())) {
            throw new HspException(ErrorCode.OWN_ACCESS, "An admin cannot change his own login address here").withDetail("error.OWN_ACCESS.loginEmail");
        }
    }

    /**
     * For the command {@code change-email}, inside the society of the person and as the operator.
     *
     * @return the key of the messages, to ask what became of the two mails; and whether there was an old address that can get one
     */
    public OperatorChange changeByOperator(MobileNumber mobile, EmailAddress address) {
        Facts before = addresses.factsByMobile(mobile).orElseThrow(() -> new HspException(ErrorCode.NOT_FOUND, "No person with this number"));
        try {
            return changes.underLocks(mobile, () -> {
                Facts person = addresses.facts(before.memberId()).orElseThrow(PersonLoginEmailService::notFound);
                AddressChanges.requireSameNumber(person, mobile);
                changes.refuseUnchanged(person, address);
                String key = changes.apply(person, address, new Actor(Path.OPERATOR, null, null));
                return new OperatorChange(key, EmailAddress.parse(person.email()).map(EmailAddress::masked).orElse(null));
            });
        } catch (HspException e) {
            changes.recordRefusal(e, before.memberId(), Path.OPERATOR);
            throw e;
        }
    }

    /** @param oldMasked the old address, masked, or null when there was none that could get a mail */
    public record OperatorChange(String messageKey, String oldMasked) {}

    private static NotFoundException notFound() {
        return new NotFoundException("Person not found");
    }
}
