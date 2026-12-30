package com.hsp.account.service;

import com.hsp.account.service.AddressChanges.Actor;
import com.hsp.account.service.AddressChanges.Path;
import com.hsp.common.audit.AuditTrail;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MailNaming;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.people.event.CommitteeRoleGiven;
import com.hsp.people.event.LoginIdentityChangedByOther;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.LoginAddresses.Facts;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Who is told when a login address or a number changed (F-025 AC-8.5, 9.5, 9.6). Everything in the transaction of the change; no text holds an address or a number.
 * The request key is the id of the change in the record of actions, so whoever has to be told about a change is told once, now or after a role was given (B-096). */
@Component
class AddressChangeMessages {

    private static final List<String> COMMITTEE = java.util.Arrays.stream(Role.values()).filter(r -> !r.isResident()).map(Enum::name).toList();

    private final NotificationService notifications;
    private final NotificationContacts contacts;
    private final LoginAddresses addresses;
    private final SocietyService societies;
    private final AuditTrail trail;
    private final Clock clock;
    private final Duration lookback;

    AddressChangeMessages(NotificationService notifications, NotificationContacts contacts, LoginAddresses addresses, SocietyService societies, AuditTrail trail,
            Clock clock, @org.springframework.beans.factory.annotation.Value("${hsp.account.committee-lookback:7d}") Duration lookback) {
        this.notifications = notifications;
        this.contacts = contacts;
        this.addresses = addresses;
        this.societies = societies;
        this.trail = trail;
        this.clock = clock;
        this.lookback = lookback;
    }

    /**
     * B-113 (D-41): the message to the former mailbox has its place before anything is changed, today or on one of the next two days. The operator's command
     * needs none: it is the way back for a person whose address was changed against his will. Without an address that can get a mail there is no message.
     *
     * @return when the message goes out; null: at once
     * @throws com.hsp.common.error.HspException {@code RATE_LIMITED} when no day has a place
     */
    Instant bookPlace(Facts person, Path path) {
        return path == Path.OPERATOR || EmailAddress.parse(person.email()).isEmpty() ? null : notifications.bookFormerAddressMail();
    }

    /** The old mailbox, the new mailbox, the person, and for a committee person the other Society Admins. Returns the request key. */
    String addressChanged(Facts person, EmailAddress address, Actor actor, Instant at, UUID change, Instant sendOldAfter) {
        String key = addressKey(change);
        // a stored text from before F-025 that is no address cannot get a mail
        EmailAddress.parse(person.email()).ifPresent(old -> mail(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD, key, person, old,
                MailNaming.mayName(old, person.email(), person.emailConfirmed()), actor, at, sendOldAfter));
        // only the person himself proved the new address (AC-8.4); one that somebody else typed is confirmed by the first login with it
        mail(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_NEW, key, person, address, MailNaming.mayName(address, address.value(), actor.path() == Path.SELF), actor, at, null);
        notifications.request(NotificationRequest.of(AccountNotificationTypes.LOGIN_EMAIL_CHANGED).key(key).recipients(RecipientRule.persons(person.memberId()))
                .value("when", when(at)).value("by", by(actor.path())).requestedBy(actor.memberId()).build());
        if (actor.path() != Path.SELF && committeeLately(person)) {
            tellTheOtherAdmins(key, person, actor.memberId(), "address");
        }
        return key;
    }

    /** AC-9.6: the same for a number that somebody else changed. */
    @EventListener
    public void onNumberChanged(LoginIdentityChangedByOther event) {
        addresses.facts(event.memberId()).filter(this::committeeLately)
                .ifPresent(person -> tellTheOtherAdmins(numberKey(event.changeId()), person, event.actorMemberId(), "number"));
    }

    /**
     * B-096: the role came after the change. The other Society Admins are told now about what others changed in the last days; a change they were told about
     * already has its request, so nothing is told twice.
     */
    @EventListener
    public void onCommitteeRoleGiven(CommitteeRoleGiven event) {
        addresses.facts(event.memberId()).ifPresent(person -> trail.loginChangesByOthers(event.memberId(), clock.instant().minus(lookback)).forEach(change ->
                tellTheOtherAdmins(change.ofNumber() ? numberKey(change.id()) : addressKey(change.id()), person, change.byMember(), change.byOperator(),
                        change.ofNumber() ? "number" : "address")));
    }

    private static String addressKey(UUID change) {
        return "login-email:" + change;
    }

    private static String numberKey(UUID change) {
        return "login-number:" + change;
    }

    /** Has a committee role, or had one at any moment of the last days (D-28): taking the role away first keeps nothing secret. */
    private boolean committeeLately(Facts person) {
        return person.committee() || trail.hadRoleSince(person.memberId(), COMMITTEE, clock.instant().minus(lookback));
    }

    private void mail(String type, String key, Facts person, EmailAddress to, boolean named, Actor actor, Instant at, Instant sendAfter) {
        NotificationRequest.Builder mail = NotificationRequest.of(type).key(key).recipients(RecipientRule.persons(person.memberId())).toAddress(to).notBefore(sendAfter)
                .value("society", Value.text(societies.nameOf(SocietyContext.require()))).value("when", when(at)).value("by", by(actor.path())).requestedBy(actor.memberId());
        notifications.requestNow((named ? mail.value("name", Value.text(person.name())) : mail.unnamed()).build());
    }

    /** Every Active Society Admin except the one who acted; when it was the operator, except the person himself, who has his own message (N-5). */
    private void tellTheOtherAdmins(String key, Facts person, UUID actor, String what) {
        tellTheOtherAdmins(key, person, actor, actor == null, what);
    }

    private void tellTheOtherAdmins(String key, Facts person, UUID actor, boolean operator, String what) {
        UUID except = actor == null ? person.memberId() : actor;
        List<ContactFacts> admins = contacts.membersWithRoles(Set.of(Role.SOCIETY_ADMIN));
        UUID[] others = admins.stream().map(ContactFacts::memberId).filter(id -> !id.equals(except)).toArray(UUID[]::new);
        if (others.length == 0) {
            return;
        }
        // by his name also when he is no Society Admin any more
        Value who = operator ? Value.label("loginemail.who.operator") : Value.text(contacts.contacts(List.of(actor)).get(actor).name());
        notifications.request(NotificationRequest.of(AccountNotificationTypes.COMMITTEE_LOGIN_CHANGED).key(key).recipients(RecipientRule.persons(others))
                .value("who", who).value("what", Value.label("loginemail.what." + what)).value("person", Value.text(person.name())).requestedBy(actor).build());
    }

    private static Value when(Instant at) {
        return Value.text(DateText.dateTime(at));
    }

    private static Value by(Path path) {
        return Value.label("loginemail.by." + path.name().toLowerCase(java.util.Locale.ROOT));
    }
}
