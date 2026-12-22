package com.hsp.notification.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.delivery.ChannelSenders;
import com.hsp.notification.dto.MyNotificationSettings;
import com.hsp.notification.dto.MyNotificationSettings.MyCategorySettings;
import com.hsp.notification.dto.MyNotificationSettings.MyEmailState;
import com.hsp.notification.dto.MyNotificationSettings.PreferenceSwitch;
import com.hsp.notification.dto.MyNotificationSettingsUpdate;
import com.hsp.notification.dto.SocietyNotificationSettingsView.NotificationChannelStatus;
import com.hsp.notification.dto.SocietyNotificationSettingsView.SetupState;
import com.hsp.notification.entity.Preference;
import com.hsp.notification.repository.PreferenceRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-9, design 5.12 (N6, N7): a person's own push and e-mail switches per Category. Always the caller's member id from the login,
 * never from the request (AC-9.5), so nobody else (the committee included) can read or change them. Only Categories shown to the
 * caller's roles (AC-9.6); the inbox is always on; a mandatory Category ("Account") is locked on (AC-9.3); no row = the Category's
 * default (AC-9.4). The channel planner reads the same rows when a Notification is made (AC-9.2).
 */
@Service
public class PreferenceService {

    /** The Channels a person may switch (the inbox is always on). */
    static final Set<Channel> SWITCHABLE = Set.of(Channel.PUSH, Channel.EMAIL);

    private final NotificationCatalogue catalogue;
    private final PreferenceRepository preferences;
    private final NotificationContacts contacts;
    private final ChannelSenders senders;
    private final NotificationStore store;
    private final AdvisoryLock lock;

    public PreferenceService(NotificationCatalogue catalogue, PreferenceRepository preferences, NotificationContacts contacts,
            ChannelSenders senders, NotificationStore store, AdvisoryLock lock) {
        this.catalogue = catalogue;
        this.preferences = preferences;
        this.contacts = contacts;
        this.senders = senders;
        this.store = store;
        this.lock = lock;
    }

    @Transactional(readOnly = true)
    public MyNotificationSettings get(CurrentUser caller) {
        return view(caller.memberId(), facts(caller));
    }

    /** All switches are checked first; any refused one leaves everything as it was. Several items for one switch: the last one wins. */
    @Transactional
    public MyNotificationSettings save(CurrentUser caller, MyNotificationSettingsUpdate request) {
        lock.lock("notify-member:" + caller.memberId());
        ContactFacts me = facts(caller);
        Map<String, NotificationCategory> shown = shownTo(me.roles());
        Map<String, Boolean> wanted = new LinkedHashMap<>();
        List<FieldViolation> bad = new java.util.ArrayList<>();
        for (int i = 0; i < request.preferences().size(); i++) {
            var item = request.preferences().get(i);
            NotificationCategory category = shown.get(item.category());
            if (category == null) {
                bad.add(new FieldViolation("preferences[" + i + "].category", "validation.invalid"));
            } else if (!SWITCHABLE.contains(item.channel())) {
                bad.add(new FieldViolation("preferences[" + i + "].channel", "validation.invalid"));
            } else if (category.mandatory()) {
                throw new HspException(ErrorCode.PREFERENCE_LOCKED, "Category " + category.code() + " is mandatory").with("category", category.code());
            } else {
                wanted.put(item.category() + ":" + item.channel(), item.enabled());
            }
        }
        if (!bad.isEmpty()) {
            throw new HspException(ErrorCode.VALIDATION_FAILED, bad.size() + " switch(es) are not allowed", bad, bad.size());
        }
        Map<String, Preference> have = new HashMap<>();
        for (Preference p : preferences.findByMemberId(caller.memberId())) {
            have.put(p.getCategory() + ":" + p.getChannel(), p);
        }
        for (Map.Entry<String, Boolean> w : wanted.entrySet()) {
            Preference p = have.get(w.getKey());
            if (p != null) {
                p.setEnabled(w.getValue());
            } else {
                int colon = w.getKey().indexOf(':');
                preferences.save(new Preference(caller.memberId(), w.getKey().substring(0, colon),
                        Channel.valueOf(w.getKey().substring(colon + 1)), w.getValue()));
            }
        }
        preferences.flush();
        return view(caller.memberId(), me);
    }

    private ContactFacts facts(CurrentUser caller) {
        ContactFacts me = contacts.contacts(List.of(caller.memberId())).get(caller.memberId());
        if (me == null) {
            throw new com.hsp.common.error.NotFoundException("Member not found");
        }
        return me;
    }

    /** The Categories of the catalogue whose {@code shownTo} meets one of the roles (AC-9.6). */
    private Map<String, NotificationCategory> shownTo(Set<Role> roles) {
        Map<String, NotificationCategory> out = new LinkedHashMap<>();
        catalogue.categories().stream().filter(c -> c.shownTo().stream().anyMatch(roles::contains))
                .sorted(Comparator.comparing((NotificationCategory c) -> c.mandatory()).thenComparing(NotificationCategory::code))
                .forEach(c -> out.put(c.code(), c));
        return out;
    }

    private MyNotificationSettings view(UUID member, ContactFacts me) {
        Map<String, Boolean> rows = new HashMap<>();
        for (Preference p : preferences.findByMemberId(member)) {
            rows.put(p.getCategory() + ":" + p.getChannel(), p.isEnabled());
        }
        List<MyCategorySettings> categories = shownTo(me.roles()).values().stream().map(c -> new MyCategorySettings(c.code(), "ALWAYS",
                switchOf(c, rows.get(c.code() + ":" + Channel.PUSH)), switchOf(c, rows.get(c.code() + ":" + Channel.EMAIL)))).toList();
        NotificationChannelStatus channels = new NotificationChannelStatus(setup(Channel.EMAIL), setup(Channel.PUSH));
        String address = me.email() == null || me.email().isBlank() ? null : me.email();
        return new MyNotificationSettings(categories, new MyEmailState(address, address != null && me.emailConfirmed()), channels,
                store.deviceCount(member));
    }

    private static PreferenceSwitch switchOf(NotificationCategory c, Boolean row) {
        return c.mandatory() ? new PreferenceSwitch(true, true) : new PreferenceSwitch(Objects.requireNonNullElse(row, c.defaultOn()), false);
    }

    private SetupState setup(Channel channel) {
        return senders.of(channel).isPresent() ? SetupState.SET_UP : SetupState.NOT_SET_UP;
    }
}
