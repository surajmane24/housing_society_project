package com.hsp.account.service;

import com.hsp.account.service.AddressChanges.Actor;
import com.hsp.account.service.AddressChanges.Path;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MailNaming;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.people.event.LoginIdentityChangedByOther;
import com.hsp.people.service.LoginAddresses;
import com.hsp.people.service.LoginAddresses.Facts;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.society.service.SocietyService;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Who is told when a login address or a number changed (F-025 AC-8.5, 9.5, 9.6). Everything in the transaction of the change; no text holds an address or a number. */
@Component
class AddressChangeMessages {

    private final NotificationService notifications;
    private final NotificationContacts contacts;
    private final LoginAddresses addresses;
    private final SocietyService societies;

    AddressChangeMessages(NotificationService notifications, NotificationContacts contacts, LoginAddresses addresses, SocietyService societies) {
        this.notifications = notifications;
        this.contacts = contacts;
        this.addresses = addresses;
        this.societies = societies;
    }

    /** The old mailbox, the new mailbox, the person, and for a committee person the other Society Admins. Returns the request key. */
    String addressChanged(Facts person, EmailAddress address, Actor actor, Instant at) {
        String key = "login-email:" + UUID.randomUUID();
        // a stored text from before F-025 that is no address cannot get a mail
        EmailAddress.parse(person.email()).ifPresent(old -> mail(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_OLD, key, person, old,
                MailNaming.mayName(old, person.email(), person.emailConfirmed()), actor, at));
        // only the person himself proved the new address (AC-8.4); one that somebody else typed is confirmed by the first login with it
        mail(AccountNotificationTypes.LOGIN_EMAIL_CHANGED_NEW, key, person, address, MailNaming.mayName(address, address.value(), actor.path() == Path.SELF), actor, at);
        notifications.request(NotificationRequest.of(AccountNotificationTypes.LOGIN_EMAIL_CHANGED).key(key).recipients(RecipientRule.persons(person.memberId()))
                .value("when", when(at)).value("by", by(actor.path())).requestedBy(actor.memberId()).build());
        if (actor.path() != Path.SELF) {
            tellTheOtherAdmins(key, person, actor.memberId(), "address");
        }
        return key;
    }

    /** AC-9.6: the same for a number that somebody else changed. */
    @EventListener
    public void onNumberChanged(LoginIdentityChangedByOther event) {
        addresses.facts(event.memberId()).ifPresent(person -> tellTheOtherAdmins("login-number:" + UUID.randomUUID(), person, event.actorMemberId(), "number"));
    }

    private void mail(String type, String key, Facts person, EmailAddress to, boolean named, Actor actor, Instant at) {
        NotificationRequest.Builder mail = NotificationRequest.of(type).key(key).recipients(RecipientRule.persons(person.memberId())).toAddress(to)
                .value("society", Value.text(societies.nameOf(SocietyContext.require()))).value("when", when(at)).value("by", by(actor.path())).requestedBy(actor.memberId());
        notifications.requestNow((named ? mail.value("name", Value.text(person.name())) : mail.unnamed()).build());
    }

    /** Every Active Society Admin except the one who acted; when it was the operator, except the person himself, who has his own message (N-5). */
    private void tellTheOtherAdmins(String key, Facts person, UUID actor, String what) {
        if (!person.committee()) {
            return;
        }
        UUID except = actor == null ? person.memberId() : actor;
        List<ContactFacts> admins = contacts.membersWithRoles(Set.of(Role.SOCIETY_ADMIN));
        UUID[] others = admins.stream().map(ContactFacts::memberId).filter(id -> !id.equals(except)).toArray(UUID[]::new);
        if (others.length == 0) {
            return;
        }
        Value who = admins.stream().filter(a -> a.memberId().equals(actor)).findFirst().map(a -> Value.text(a.name())).orElse(Value.label("loginemail.who.operator"));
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
