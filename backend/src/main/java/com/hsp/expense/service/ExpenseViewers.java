package com.hsp.expense.service;

import com.hsp.common.security.Permission;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Who of these members may see expenses now: Active, with roles that give {@code EXPENSES_VIEW}. For messages, which have no caller. */
@Component
class ExpenseViewers {

    private final NotificationContacts members;

    ExpenseViewers(NotificationContacts members) {
        this.members = members;
    }

    Set<UUID> among(Collection<UUID> memberIds) {
        return members.contacts(memberIds).values().stream().filter(m -> m.isActive() && RolePermissions.of(m.roles()).contains(Permission.EXPENSES_VIEW)).map(ContactFacts::memberId)
                .collect(Collectors.toSet());
    }
}
