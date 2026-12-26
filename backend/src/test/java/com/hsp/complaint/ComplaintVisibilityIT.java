package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.service.ComplaintVisibility;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** US-5 through every door there is in this slice: both lists, both details, and the same rule for people who are not the caller. Always with the next request. */
class ComplaintVisibilityIT extends ComplaintApiSupport {

    @Autowired ComplaintVisibility visibility;
    @Autowired ComplaintRepository complaints;
    @Autowired TransactionTemplate tx;

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;
    UUID id;
    UUID common;

    @BeforeEach
    void twoComplaintsOfOnePerson() {
        handler = handler();
        raiser = person(handler, "Ramesh Kulkarni", Role.OWNER);
        flat = flat(handler);
        link(raiser, flat, "OWNER", null);
        id = complaint(raiser, flat);
        common = complaint(raiser, null, "place", "Gate 2");
        for (UUID c : List.of(id, common)) {
            entry(raiser, c, "RAISED", "RAISER");
        }
    }

    // ---- what one person sees ----

    /** HANDLER, RAISER, both, or nothing: every door gives the same answer. */
    private Set<View> sees(LoggedIn who, UUID complaint) throws Exception {
        View asOther = SocietyContext.runAs(raiser.society().getId(), () -> visibility.viewsOf(List.of(who.member().getId()), complaints.findById(complaint).orElseThrow())).get(who.member().getId());
        boolean asHandler = opens(who, ALL, complaint, 403);
        boolean asRaiser = opens(who, MINE, complaint, 404);
        Set<View> out = asHandler ? asRaiser ? Set.of(View.HANDLER, View.RAISER) : Set.of(View.HANDLER) : asRaiser ? Set.of(View.RAISER) : Set.of();
        assertThat(asOther).as("the rule for somebody who is not the caller").isEqualTo(asHandler ? View.HANDLER : asRaiser ? View.RAISER : null);
        return out;
    }

    private boolean opens(LoggedIn who, String api, UUID complaint, int refusal) throws Exception {
        MockHttpServletResponse list = fetch(who, api).andReturn().getResponse();
        MockHttpServletResponse one = fetch(who, api + "/" + complaint).andReturn().getResponse();
        if (list.getStatus() == 403) {
            assertThat(one.getStatus()).isEqualTo(403);
            return false;
        }
        assertThat(list.getStatus()).isEqualTo(200);
        List<String> ids = JsonPath.read(list.getContentAsString(StandardCharsets.UTF_8), "$.items[*].id");
        boolean listed = ids.contains(complaint.toString());
        assertThat(one.getStatus()).as("the details say the same as the list").isEqualTo(listed ? 200 : 404);
        assertThat(refusal == 403 && !listed).as("a handler sees every complaint of the society").isFalse();
        return listed;
    }

    private void setRoles(LoggedIn who, Role... roles) {
        db.update("update society_member set roles = string_to_array(?, ',')::varchar(32)[] where id = ?", Arrays.stream(roles).map(Role::name).collect(Collectors.joining(",")), who.member().getId());
    }

    private LoggedIn living(String name, Role role, UUID in) {
        LoggedIn p = person(handler, name, role);
        link(p, in, role == Role.FAMILY_MEMBER ? "FAMILY" : role.name(), null);
        return p;
    }

    // ---- the tests ----

    @Test
    void theRaiserAndTheHandlers() throws Exception {
        assertThat(sees(raiser, id)).containsExactly(View.RAISER);
        assertThat(sees(raiser, common)).containsExactly(View.RAISER);
        assertThat(sees(handler, id)).containsExactly(View.HANDLER);
        assertThat(sees(person(handler, "Sunita Rao", Role.SOCIETY_ADMIN), common)).containsExactly(View.HANDLER);
    }

    /** AC-5.3, AC-5.4, AC-5.8: nobody else of the flat, nobody else of the society, not the Treasurer. */
    @Test
    void nobodyElse() throws Exception {
        UUID another = flat(handler);
        for (LoggedIn other : List.of(living("Co-owner", Role.OWNER, flat), living("Tenant", Role.TENANT, flat), living("Family", Role.FAMILY_MEMBER, flat), living("Neighbour", Role.OWNER, another),
                person(handler, "Treasurer", Role.TREASURER), living("Not linked", Role.OWNER, another))) {
            assertThat(sees(other, id)).as(other.member().getId().toString()).isEmpty();
            assertThat(sees(other, common)).isEmpty();
        }
    }

    /** AC-5.3 the other way round: a complaint of the tenant and one of the family are hidden from the owner. */
    @Test
    void theOwnerDoesNotSeeWhatHisTenantOrFamilyRaised() throws Exception {
        for (Role role : List.of(Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn other = living("Asha Patil", role, flat);
            UUID theirs = complaint(other, flat);
            assertThat(sees(other, theirs)).as(role.name()).containsExactly(View.RAISER);
            assertThat(sees(raiser, theirs)).as(role.name()).isEmpty();
        }
    }

    /** AC-5.5, AC-5.7. */
    @Test
    void theRaiserMovesOutAndIn() throws Exception {
        UUID second = flat(handler);
        link(raiser, second, "TENANT", null);
        UUID ofSecond = complaint(raiser, second);
        moveOut(raiser, flat);
        assertThat(sees(raiser, id)).as("not of the flat he left").isEmpty();
        assertThat(sees(raiser, common)).containsExactly(View.RAISER);
        assertThat(sees(raiser, ofSecond)).containsExactly(View.RAISER);
        LoggedIn next = living("New owner", Role.OWNER, flat);
        assertThat(sees(next, id)).as("nothing of earlier residents").isEmpty();
        // back in the same flat, now as a tenant
        link(raiser, flat, "TENANT", null);
        assertThat(sees(raiser, id)).containsExactly(View.RAISER);
    }

    /** AC-5.6, R-6: without any flat there is one answer, 403, before an id is looked at. */
    @Test
    void theRaiserLeavesTheSociety() throws Exception {
        moveOut(raiser, flat);
        for (String path : List.of(MINE, MINE + "/" + id, MINE + "/" + common, MINE + "/" + UUID.randomUUID())) {
            refused(fetch(raiser, path), 403, "COMPLAINTS_NOT_LINKED");
        }
        assertThat(sees(raiser, common)).isEmpty();
        assertThat(sees(handler, id)).containsExactly(View.HANDLER);
        assertThat(ComplaintVisibilityIT.<String>read(fetch(handler, ALL + "/" + id), "$.raiser.mark")).isEqualTo("LEFT_SOCIETY");
    }

    @Test
    void aDeactivatedPersonSeesNothing() throws Exception {
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", raiser.member().getId());
        assertThat(fetch(raiser, MINE + "/" + id).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(SocietyContext.runAs(raiser.society().getId(), () -> visibility.viewsOf(List.of(raiser.member().getId(), handler.member().getId()), complaints.findById(id).orElseThrow())))
                .isEqualTo(Map.of(handler.member().getId(), View.HANDLER));
        assertThat(ComplaintVisibilityIT.<String>read(fetch(handler, ALL + "/" + id), "$.raiser.mark")).isEqualTo("LEFT_SOCIETY");
    }

    /** AC-5.9: by the role of this moment, with the same token. */
    @Test
    void aRoleIsGivenAndTaken() throws Exception {
        assertThat(sees(raiser, id)).containsExactly(View.RAISER);
        setRoles(raiser, Role.OWNER, Role.COMMITTEE_MEMBER);
        assertThat(sees(raiser, id)).as("the handler view, and his own list").containsExactlyInAnyOrder(View.HANDLER, View.RAISER);
        UUID other = complaint(living("Asha Patil", Role.TENANT, flat), flat);
        assertThat(sees(raiser, other)).containsExactly(View.HANDLER);
        setRoles(raiser, Role.OWNER);
        assertThat(sees(raiser, other)).isEmpty();
        assertThat(sees(raiser, id)).containsExactly(View.RAISER);
        setRoles(handler, Role.TREASURER);
        assertThat(sees(handler, id)).isEmpty();
    }

    /** The door of the steps (from slice 2 on): the row is locked and the answer is the same. */
    @Test
    void theLockedReadSaysTheSame() {
        LoggedIn coOwner = living("Co-owner", Role.OWNER, flat);
        assertThat(lockedRead(raiser, View.RAISER)).isEqualTo("found");
        assertThat(lockedRead(raiser, View.HANDLER)).isEqualTo("NOT_FOUND");
        assertThat(lockedRead(handler, View.HANDLER)).isEqualTo("found");
        assertThat(lockedRead(handler, View.RAISER)).isEqualTo("COMPLAINTS_NOT_LINKED");
        assertThat(lockedRead(coOwner, View.RAISER)).isEqualTo("NOT_FOUND");
        moveOut(raiser, flat);
        assertThat(lockedRead(raiser, View.RAISER)).isEqualTo("COMPLAINTS_NOT_LINKED");
    }

    private String lockedRead(LoggedIn who, View view) {
        CurrentUser caller = new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), RolePermissions.of(who.member().getRoles()));
        return SocietyContext.runAs(who.society().getId(), () -> tx.execute(t -> {
            try {
                assertThat(visibility.findForUpdate(caller, id, view).getId()).isEqualTo(id);
                assertThat(tryLockFromOutside()).as("the row is locked").isFalse();
                return "found";
            } catch (HspException e) {
                t.setRollbackOnly();
                return e.code().name();
            }
        }));
    }

    /** {@link OwnerJdbc} has its own connection. */
    private boolean tryLockFromOutside() {
        return !db.queryForList("select id from complaint where id = ? for update skip locked", UUID.class, id).isEmpty();
    }

    /** AC-5.10, for a handler and for a resident; a handler of society B is a stranger here. */
    @Test
    void anotherSocietySeesNothing() throws Exception {
        LoggedIn stranger = handler();
        LoggedIn resident = owner(stranger, "Stranger");
        for (UUID c : List.of(id, common)) {
            refused(fetch(stranger, ALL + "/" + c), 404, "NOT_FOUND");
            refused(fetch(resident, MINE + "/" + c), 404, "NOT_FOUND");
        }
        assertThat(ComplaintVisibilityIT.<Integer>read(fetch(stranger, ALL), "$.totalItems")).isZero();
        assertThat(SocietyContext.runAs(stranger.society().getId(), () -> complaints.findById(id))).isEmpty();
    }

    /** AC-5.2. */
    @Test
    void withoutALoginNothing() throws Exception {
        for (String path : List.of(MINE, MINE + "/" + id, ALL, ALL + "/" + id, ALL + "/handlers")) {
            assertThat(mvc.perform(MockMvcRequestBuilders.get(path)).andReturn().getResponse().getStatus()).as(path).isEqualTo(401);
        }
    }

    /** "Not yours" and "not there" are the same answer, letter by letter. */
    @Test
    void oneAnswerForNotYoursAndNotThere() throws Exception {
        LoggedIn coOwner = living("Co-owner", Role.OWNER, flat);
        assertThat(problem(coOwner, id)).isEqualTo(problem(coOwner, UUID.randomUUID()));
    }

    private String problem(LoggedIn who, UUID complaint) throws Exception {
        MockHttpServletResponse r = fetch(who, MINE + "/" + complaint).andReturn().getResponse();
        assertThat(r.getStatus()).isEqualTo(404);
        Map<String, Object> body = JsonPath.read(r.getContentAsString(StandardCharsets.UTF_8), "$");
        return body.toString().replace(complaint.toString(), "id").replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "request").replaceAll("\\d{4}-\\d\\d-\\d\\dT[^,}]*", "time");
    }
}
