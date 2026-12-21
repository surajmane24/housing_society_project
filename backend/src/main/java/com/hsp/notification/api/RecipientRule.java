package com.hsp.notification.api;

import com.hsp.common.security.Role;
import com.hsp.flat.entity.LinkRelation;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Glossary "Recipient rule": who should get a Notification, resolved when the request is processed (BR-4). A later rule kind is a
 * new record here plus one {@link RecipientRuleResolver} bean (recipe 2.3 step 5).
 */
public sealed interface RecipientRule {

    /** The stored {@code kind} of the rule (column {@code recipient_rule}). */
    String kind();

    /** Named members of this society. */
    record Persons(List<UUID> memberIds) implements RecipientRule {
        public Persons {
            memberIds = List.copyOf(memberIds);
            if (memberIds.isEmpty()) {
                throw new IllegalArgumentException("Persons needs at least one member");
            }
        }

        @Override
        public String kind() {
            return "PERSONS";
        }
    }

    /** The persons with a current link of these relations to the flat (AC-1.5). */
    record FlatResidents(UUID flatId, Set<LinkRelation> relations) implements RecipientRule {
        public FlatResidents {
            Objects.requireNonNull(flatId, "flatId");
            if (relations == null || relations.isEmpty()) {
                throw new IllegalArgumentException("FlatResidents needs at least one relation");
            }
            relations = Set.copyOf(EnumSet.copyOf(relations));
        }

        @Override
        public String kind() {
            return "FLAT_RESIDENTS";
        }
    }

    /** The members with one of these roles in this society. */
    record SocietyRoles(Set<Role> roles) implements RecipientRule {
        public SocietyRoles {
            if (roles == null || roles.isEmpty()) {
                throw new IllegalArgumentException("SocietyRoles needs at least one role");
            }
            roles = Set.copyOf(EnumSet.copyOf(roles));
        }

        @Override
        public String kind() {
            return "SOCIETY_ROLES";
        }
    }

    static RecipientRule persons(UUID... memberIds) {
        return new Persons(List.of(memberIds));
    }

    static RecipientRule flatResidents(UUID flatId, LinkRelation... relations) {
        return new FlatResidents(flatId, Set.of(relations));
    }

    static RecipientRule societyRoles(Role... roles) {
        return new SocietyRoles(Set.of(roles));
    }
}
