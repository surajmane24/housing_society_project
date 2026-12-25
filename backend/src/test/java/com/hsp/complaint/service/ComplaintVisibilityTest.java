package com.hsp.complaint.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.complaint.dto.HandlerRaiser.Mark;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.service.ComplaintVisibility.PersonFacts;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** AC-5.1 and every person of the table of AC-5.14, for a flat complaint and for one about a common area. The rule alone, without a database. */
class ComplaintVisibilityTest {

    private static final UUID RAISER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final UUID FLAT = UUID.randomUUID();
    private static final UUID OTHER_FLAT = UUID.randomUUID();
    private static final Instant AT = Instant.parse("2026-12-24T06:00:00Z");
    private static final Complaint OF_THE_FLAT = complaint(FLAT);
    private static final Complaint COMMON = complaint(null);

    private static Complaint complaint(UUID flat) {
        return new Complaint(1, ComplaintCategory.LIFT, flat == null ? ComplaintAbout.COMMON_AREA : ComplaintAbout.FLAT, flat, null, "Lift stops", "It stops between two floors.", RAISER, AT,
                AT.plus(Duration.ofHours(4)), AT.plus(Duration.ofDays(2)), UUID.randomUUID(), "0".repeat(64));
    }

    private static PersonFacts person(UUID id, boolean active, Set<Role> roles, UUID... flats) {
        return new PersonFacts(id, active, RolePermissions.of(roles), Set.of(flats));
    }

    private static Arguments row(String who, PersonFacts person, View ofTheFlat, View common) {
        return Arguments.of(who, person, ofTheFlat, common);
    }

    static Stream<Arguments> people() {
        return Stream.of(
                // handlers, with or without a flat
                row("Society Admin", person(OTHER, true, Set.of(Role.SOCIETY_ADMIN)), View.HANDLER, View.HANDLER),
                row("Committee member", person(OTHER, true, Set.of(Role.COMMITTEE_MEMBER)), View.HANDLER, View.HANDLER),
                row("Committee member who lives in the flat", person(OTHER, true, Set.of(Role.COMMITTEE_MEMBER, Role.OWNER), FLAT), View.HANDLER, View.HANDLER),
                row("handler who raised it", person(RAISER, true, Set.of(Role.COMMITTEE_MEMBER, Role.OWNER), FLAT), View.HANDLER, View.HANDLER),
                row("deactivated Society Admin", person(OTHER, false, Set.of(Role.SOCIETY_ADMIN)), null, null),
                // the Treasurer handles no complaints
                row("Treasurer", person(OTHER, true, Set.of(Role.TREASURER)), null, null),
                row("Treasurer who lives in the flat", person(OTHER, true, Set.of(Role.TREASURER, Role.OWNER), FLAT), null, null),
                row("Treasurer who raised it", person(RAISER, true, Set.of(Role.TREASURER, Role.OWNER), FLAT), View.RAISER, View.RAISER),
                // the raiser
                row("raiser as owner", person(RAISER, true, Set.of(Role.OWNER), FLAT), View.RAISER, View.RAISER),
                row("raiser as tenant", person(RAISER, true, Set.of(Role.TENANT), FLAT), View.RAISER, View.RAISER),
                row("raiser as family member", person(RAISER, true, Set.of(Role.FAMILY_MEMBER), FLAT), View.RAISER, View.RAISER),
                row("raiser with a second flat", person(RAISER, true, Set.of(Role.OWNER), FLAT, OTHER_FLAT), View.RAISER, View.RAISER),
                row("raiser who left the flat for another one", person(RAISER, true, Set.of(Role.OWNER), OTHER_FLAT), null, View.RAISER),
                row("raiser who left the society", person(RAISER, true, Set.of(Role.OWNER)), null, null),
                row("deactivated raiser", person(RAISER, false, Set.of(Role.OWNER), FLAT), null, null),
                row("raiser without any role", person(RAISER, true, Set.of(), FLAT), null, null),
                // everybody else of the same flat
                row("co-owner", person(OTHER, true, Set.of(Role.OWNER), FLAT), null, null),
                row("owner of the rented flat, or the tenant of the owner", person(OTHER, true, Set.of(Role.OWNER, Role.TENANT), FLAT), null, null),
                row("co-tenant", person(OTHER, true, Set.of(Role.TENANT), FLAT), null, null),
                row("family member of the flat", person(OTHER, true, Set.of(Role.FAMILY_MEMBER), FLAT), null, null),
                row("resident of another flat", person(OTHER, true, Set.of(Role.OWNER), OTHER_FLAT), null, null));
    }

    @ParameterizedTest(name = "{0}: {2}, common area {3}")
    @MethodSource("people")
    void whoSeesWhat(String who, PersonFacts person, View ofTheFlat, View common) {
        assertThat(ComplaintVisibility.viewOf(person, OF_THE_FLAT)).isEqualTo(Optional.ofNullable(ofTheFlat));
        assertThat(ComplaintVisibility.viewOf(person, COMMON)).isEqualTo(Optional.ofNullable(common));
    }

    /** Trap 6: a handler gets the handler view, and "is he the raiser" is another question. */
    @Test
    void aHandlerWhoRaisedItIsBoth() {
        PersonFacts both = person(RAISER, true, Set.of(Role.COMMITTEE_MEMBER, Role.OWNER), FLAT);
        assertThat(ComplaintVisibility.viewOf(both, OF_THE_FLAT)).contains(View.HANDLER);
        assertThat(ComplaintVisibility.isRaiser(both, OF_THE_FLAT)).isTrue();
        PersonFacts moved = person(RAISER, true, Set.of(Role.COMMITTEE_MEMBER, Role.OWNER), OTHER_FLAT);
        assertThat(ComplaintVisibility.viewOf(moved, OF_THE_FLAT)).contains(View.HANDLER);
        assertThat(ComplaintVisibility.isRaiser(moved, OF_THE_FLAT)).isFalse();
        assertThat(ComplaintVisibility.isRaiser(moved, COMMON)).isTrue();
    }

    /** AC-2.8: with a flat and a resident role, whatever other roles there are. */
    @Test
    void whoHasAListOfHisOwn() {
        for (Role role : Role.values()) {
            boolean resident = EnumSet.of(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER).contains(role);
            assertThat(ComplaintVisibility.hasResidentAccess(person(OTHER, true, Set.of(role), FLAT))).as("%s with a flat", role).isEqualTo(resident);
            assertThat(ComplaintVisibility.hasResidentAccess(person(OTHER, true, Set.of(role)))).as("%s without a flat", role).isFalse();
        }
    }

    /** AC-5.6. */
    @Test
    void theMarkOfARaiserWhoLeft() {
        for (Complaint c : List.of(OF_THE_FLAT, COMMON)) {
            assertThat(HandlerComplaintViews.mark(c, true, Set.of(FLAT))).isEqualTo(Mark.NONE);
            assertThat(HandlerComplaintViews.mark(c, true, Set.of())).isEqualTo(Mark.LEFT_SOCIETY);
            assertThat(HandlerComplaintViews.mark(c, false, Set.of(FLAT))).isEqualTo(Mark.LEFT_SOCIETY);
        }
        assertThat(HandlerComplaintViews.mark(OF_THE_FLAT, true, Set.of(OTHER_FLAT))).isEqualTo(Mark.LEFT_FLAT);
        assertThat(HandlerComplaintViews.mark(COMMON, true, Set.of(OTHER_FLAT))).isEqualTo(Mark.NONE);
    }

    /** AC-13.1, AC-13.4: the moment itself is still in time. */
    @Test
    void whatIsPastItsTarget() {
        assertThat(HandlerComplaintViews.pastTarget(COMMON, COMMON.getSolveBy())).isFalse();
        assertThat(HandlerComplaintViews.pastTarget(COMMON, COMMON.getSolveBy().plusMillis(1))).isTrue();
        assertThat(HandlerComplaintViews.answerMet(COMMON, COMMON.getAnswerBy())).isNull();
        assertThat(HandlerComplaintViews.answerMet(COMMON, COMMON.getAnswerBy().plusMillis(1))).isFalse();
    }
}
