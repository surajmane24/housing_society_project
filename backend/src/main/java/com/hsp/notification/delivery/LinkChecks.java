package com.hsp.notification.delivery;

import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.flat.service.FlatRecipients.FlatMember;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SEC-7 (Manager slice E review E4 a, T-END): just before the send, a Delivery of a Notification of a <b>relation-bound Category with a
 * flat</b> (money types, R-6a) is Skipped {@code NO_LONGER_LINKED} when its person no longer holds a current link to that flat with one
 * of the Notification's stored audience relations (empty = any current link, BR-17). The same rule as
 * {@code InboxItemRepository.VISIBLE}, so push and e-mail follow the inbox: a link that ended, or a relation that changed (an owner who
 * is now a tenant of the same flat), stops a Delivery that was Queued, Held in quiet hours or waiting for a retry. Deliveries of other
 * Categories (notices, Account, Committee alerts) and of Notifications without a flat are never touched. One query per claimed batch,
 * and none when the batch has no such Delivery; each Delivery is matched by its own flat and member only, so a batch never mixes them.
 */
@Component
public class LinkChecks {

    private final NotificationCatalogue catalogue;
    private final FlatRecipients flats;
    private final TransactionTemplate readTx;

    public LinkChecks(NotificationCatalogue catalogue, FlatRecipients flats, PlatformTransactionManager transactions) {
        this.catalogue = catalogue;
        this.flats = flats;
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
    }

    /** The facts for one batch of claimed Deliveries (run with the society of the batch set). */
    public Round round(List<ClaimedDelivery> claimed) {
        Set<String> bound = catalogue.categories().stream().filter(NotificationCategory::relationBound).map(NotificationCategory::code)
                .collect(Collectors.toSet());
        List<ClaimedDelivery> checked = claimed.stream().filter(c -> c.flatId() != null && bound.contains(c.category())).toList();
        if (checked.isEmpty()) {
            return new Round(bound, Map.of());
        }
        Set<UUID> flatIds = checked.stream().map(ClaimedDelivery::flatId).collect(Collectors.toSet());
        Set<UUID> memberIds = checked.stream().map(ClaimedDelivery::memberId).collect(Collectors.toSet());
        Map<FlatMember, Set<LinkRelation>> current = readTx.execute(s -> flats.currentRelationsBetween(flatIds, memberIds));
        return new Round(bound, current == null ? Map.of() : current);
    }

    /** One batch: answers per Delivery from the links read for the batch. */
    public static final class Round {
        private final Set<String> bound;
        private final Map<FlatMember, Set<LinkRelation>> current;

        Round(Set<String> bound, Map<FlatMember, Set<LinkRelation>> current) {
            this.bound = bound;
            this.current = current;
        }

        /** True when this Delivery must not go out: relation-bound with a flat, and no current link of a stored relation. */
        public boolean noLongerLinked(ClaimedDelivery c) {
            if (c.flatId() == null || !bound.contains(c.category())) {
                return false;
            }
            Set<LinkRelation> held = current.getOrDefault(new FlatMember(c.flatId(), c.memberId()), Set.of());
            if (held.isEmpty()) {
                return true;
            }
            Set<LinkRelation> stored = relations(c.audienceRelations());
            return !stored.isEmpty() && held.stream().noneMatch(stored::contains);
        }

        /** {@code OWNER,TENANT} → the relations; empty (rules that name persons, rows from before V19) = any link. */
        static Set<LinkRelation> relations(String audienceRelations) {
            Set<LinkRelation> out = EnumSet.noneOf(LinkRelation.class);
            if (audienceRelations == null || audienceRelations.isBlank()) {
                return out;
            }
            for (String r : audienceRelations.split(",")) {
                out.add(LinkRelation.valueOf(r.strip()));
            }
            return out;
        }
    }
}
