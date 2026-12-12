package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * AC-3.1, BR-10: every cell of the permission table of design 4a. Each role calls each protected action of /people and
 * /me; an action the role may do is never answered with 401 or 403 (it may be 404, 409 and so on, because the target is
 * made up), and every other one is answered with exactly 403. The bodies are valid, because the body is checked before
 * the permission rule runs.
 */
class PermissionMatrixIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    private record Action(String name, Permission needed, Function<UUID, MockHttpServletRequestBuilder> request) {}

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static List<Action> actions() {
        String version = "{\"version\":0}";
        List<Action> all = new ArrayList<>();
        all.add(new Action("GET /people", Permission.PEOPLE_VIEW, id -> get("/api/v1/people")));
        all.add(new Action("GET /people/{id}", Permission.PEOPLE_VIEW, id -> get("/api/v1/people/" + id)));
        all.add(new Action("POST /people", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people"),
                "{\"name\":\"Matrix Person\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")));
        all.add(new Action("PUT /people/{id}", Permission.PEOPLE_EDIT, id -> json(put("/api/v1/people/" + id),
                "{\"name\":\"Matrix Person\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":0}")));
        all.add(new Action("PUT /people/{id}/mobile", Permission.PEOPLE_EDIT, id -> json(put("/api/v1/people/" + id + "/mobile"),
                "{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":0}")));
        all.add(new Action("POST /people/{id}/deactivate", Permission.PEOPLE_DEACTIVATE, id -> json(post("/api/v1/people/" + id + "/deactivate"), version)));
        all.add(new Action("POST /people/{id}/reactivate", Permission.PEOPLE_DEACTIVATE, id -> json(post("/api/v1/people/" + id + "/reactivate"), version)));
        all.add(new Action("POST /people/{id}/invite/renew", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people/" + id + "/invite/renew"), version)));
        all.add(new Action("POST /people/{id}/invite/cancel", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people/" + id + "/invite/cancel"), version)));
        all.add(new Action("GET /me", Permission.PROFILE_OWN, id -> get("/api/v1/me")));
        all.add(new Action("PUT /me", Permission.PROFILE_OWN, id -> json(put("/api/v1/me"),
                "{\"name\":\"Matrix Person\",\"language\":\"en\",\"version\":0}")));
        all.add(new Action("POST /me/activation", Permission.PROFILE_OWN, id -> json(post("/api/v1/me/activation"),
                "{\"name\":\"Matrix Person\",\"language\":\"en\",\"version\":0}")));
        return all;
    }

    private void checkRoles(Set<Role> roles) throws Exception {
        Set<Permission> allowed = RolePermissions.of(roles);
        LoggedIn in = login.active(roles);
        int cells = 0;
        for (Action a : actions()) {
            int code = mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", in.bearer())).andReturn().getResponse().getStatus();
            if (allowed.contains(a.needed())) {
                assertThat(code).as("%s may do %s", roles, a.name()).isNotIn(401, 403);
            } else {
                assertThat(code).as("%s may not do %s", roles, a.name()).isEqualTo(403);
            }
            cells++;
        }
        assertThat(cells).isEqualTo(actions().size());
    }

    @Test
    void everyRoleMayDoExactlyWhatTheTableSays() throws Exception {
        for (Role role : Role.values()) {
            checkRoles(Set.of(role));
        }
    }

    @Test
    void aPersonWithSeveralRolesHasTheUnion() throws Exception {
        checkRoles(Set.of(Role.OWNER, Role.COMMITTEE_MEMBER));
        checkRoles(Set.of(Role.TREASURER, Role.TENANT));
    }

    @Test
    void withoutALoginEveryActionIsAnswered401() throws Exception {
        for (Action a : actions()) {
            assertThat(mvc.perform(a.request().apply(UUID.randomUUID())).andReturn().getResponse().getStatus()).as(a.name()).isEqualTo(401);
        }
    }

    /** An invited person has only the rights of everyone until the welcome step (AC-5.6), also an invited admin. */
    @Test
    void anInvitedAdminHasNoPeopleRightsYet() throws Exception {
        var society = login.society();
        LoggedIn invited = login.login(login.member(society, Set.of(Role.SOCIETY_ADMIN), com.hsp.people.entity.MemberStatus.INVITED), "WEB");
        for (Action a : actions()) {
            int code = mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", invited.bearer())).andReturn().getResponse().getStatus();
            if (a.needed() == Permission.PROFILE_OWN) {
                assertThat(code).as(a.name()).isNotIn(401, 403);
            } else {
                assertThat(code).as(a.name()).isEqualTo(403);
            }
        }
    }
}
