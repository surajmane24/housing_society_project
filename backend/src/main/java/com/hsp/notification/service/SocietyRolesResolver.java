package com.hsp.notification.service;

import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.RecipientRuleResolver;
import com.hsp.people.service.NotificationContacts;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Recipient rule {@code SocietyRoles}: the Active members with one of the roles. */
@Component
class SocietyRolesResolver implements RecipientRuleResolver<RecipientRule.SocietyRoles> {

    private final NotificationContacts contacts;

    SocietyRolesResolver(NotificationContacts contacts) {
        this.contacts = contacts;
    }

    @Override
    public Class<RecipientRule.SocietyRoles> ruleType() {
        return RecipientRule.SocietyRoles.class;
    }

    @Override
    public List<Candidate> candidates(RecipientRule.SocietyRoles rule) {
        return contacts.membersWithRoles(rule.roles()).stream().map(c -> new Candidate(c.memberId(), Set.of())).toList();
    }
}
