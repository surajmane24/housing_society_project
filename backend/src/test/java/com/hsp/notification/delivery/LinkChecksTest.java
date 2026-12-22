package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.security.Role;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.flat.service.FlatRecipients.FlatMember;
import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.Priority;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

/**
 * SEC-7 (T-END): the link rule of {@link LinkChecks} is the rule of {@code InboxItemRepository.VISIBLE} for relation-bound Categories
 * with a flat; it matches each Delivery by its own flat and member only (one batch never mixes flats or people), and it never touches
 * other Categories or Notifications without a flat.
 */
class LinkChecksTest {

    private static final String BOUND = Categories.BILLS_PAYMENTS;
    private static final UUID FLAT_1 = UUID.randomUUID();
    private static final UUID FLAT_2 = UUID.randomUUID();
    private static final UUID ANN = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private static ClaimedDelivery d(UUID member, String category, UUID flat, String relations) {
        return new ClaimedDelivery(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, member, Channel.EMAIL, Priority.NORMAL, "DUES_REMINDER",
                "t", "b", 1, category, flat, relations);
    }

    private static LinkChecks.Round round(Map<FlatMember, Set<LinkRelation>> links) {
        return new LinkChecks.Round(Set.of(BOUND), links);
    }

    @Test
    void aLinkOfAStoredRelationKeepsTheDeliveryAnEndedOrChangedOneSkipsIt() {
        LinkChecks.Round r = round(Map.of(new FlatMember(FLAT_1, ANN), EnumSet.of(LinkRelation.OWNER),
                new FlatMember(FLAT_2, BOB), EnumSet.of(LinkRelation.TENANT)));
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, "OWNER"))).as("still the owner").isFalse();
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, "OWNER,TENANT"))).as("one of the stored relations").isFalse();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_2, "OWNER"))).as("owner then, tenant now (R-6a)").isTrue();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_1, "TENANT"))).as("no link to that flat").isTrue();
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, "FAMILY"))).as("family relation stored, owner link held").isTrue();
    }

    @Test
    void emptyAudienceRelationsMeanAnyCurrentLink() {
        LinkChecks.Round r = round(Map.of(new FlatMember(FLAT_1, ANN), EnumSet.of(LinkRelation.FAMILY)));
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, ""))).isFalse();
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_2, ""))).isTrue();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_1, ""))).isTrue();
    }

    /** Ann holds flat 2, Bob holds flat 1: neither link answers for the other pair (no mixing of flats or people in one batch). */
    @Test
    void eachDeliveryIsMatchedByItsOwnFlatAndMemberOnly() {
        LinkChecks.Round r = round(Map.of(new FlatMember(FLAT_2, ANN), EnumSet.of(LinkRelation.OWNER),
                new FlatMember(FLAT_1, BOB), EnumSet.of(LinkRelation.OWNER)));
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, "OWNER"))).isTrue();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_2, "OWNER"))).isTrue();
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_2, "OWNER"))).isFalse();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_1, "OWNER"))).isFalse();
    }

    @Test
    void otherCategoriesAndNotificationsWithoutAFlatAreNeverTouched() {
        LinkChecks.Round r = round(Map.of());
        assertThat(r.noLongerLinked(d(ANN, "TEST_NOTICES", FLAT_1, ""))).as("a notice of a flat").isFalse();
        assertThat(r.noLongerLinked(d(ANN, Categories.ACCOUNT, null, ""))).isFalse();
        assertThat(r.noLongerLinked(d(ANN, Categories.COMMITTEE_ALERTS, null, ""))).as("BILL_RUN_FAILED").isFalse();
        assertThat(r.noLongerLinked(d(ANN, Categories.COMMITTEE_ALERTS, FLAT_1, ""))).isFalse();
        assertThat(r.noLongerLinked(d(ANN, BOUND, null, ""))).as("bound Category but no flat").isFalse();
    }

    @Test
    void oneQueryPerBatchAndNoneWithoutABoundDeliveryWithAFlat() {
        FlatRecipients flats = mock(FlatRecipients.class);
        NotificationCatalogue catalogue = mock(NotificationCatalogue.class);
        when(catalogue.categories()).thenReturn(List.of(NotificationCategory.of(BOUND, false, true, EnumSet.allOf(Role.class)).asRelationBound(),
                NotificationCategory.of(Categories.COMMITTEE_ALERTS, false, true, EnumSet.allOf(Role.class))));
        when(flats.currentRelationsBetween(any(), any())).thenReturn(Map.of(new FlatMember(FLAT_1, ANN), EnumSet.of(LinkRelation.OWNER)));
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        LinkChecks checks = new LinkChecks(catalogue, flats, tm);

        checks.round(List.of(d(ANN, Categories.COMMITTEE_ALERTS, null, ""), d(BOB, "TEST_NOTICES", FLAT_1, "")));
        verify(flats, never()).currentRelationsBetween(any(), any());

        LinkChecks.Round r = checks.round(List.of(d(ANN, BOUND, FLAT_1, "OWNER"), d(BOB, BOUND, FLAT_1, "OWNER"), d(ANN, BOUND, FLAT_2, "OWNER"),
                d(BOB, Categories.COMMITTEE_ALERTS, null, "")));
        verify(flats, times(1)).currentRelationsBetween(Set.of(FLAT_1, FLAT_2), Set.of(ANN, BOB));
        assertThat(r.noLongerLinked(d(ANN, BOUND, FLAT_1, "OWNER"))).isFalse();
        assertThat(r.noLongerLinked(d(BOB, BOUND, FLAT_1, "OWNER"))).isTrue();
    }
}
