package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The permission matrix of AC-3.1, BR-10 and AC-13.8, written once: each role calls each protected action of the list a
 * subclass gives; an action the role may do is never answered with 401 or 403 (it may be 404, 409 and so on, because the
 * target is made up), and every other one is answered with exactly 403. Bodies are valid, because the body is checked before the
 * permission rule runs. Without a login every action is 401. An invited person has only the rights of everyone until the
 * welcome step. A feature adds its endpoints to its subclass in the task that creates them.
 */
public abstract class AbstractPermissionMatrixIT extends AbstractIntegrationTest {

    @Autowired protected MockMvc mvc;
    @Autowired protected TestLogin login;

    /** One protected action: its name, the permissions of which any one allows it, and a request for a made-up target id. */
    public record Action(String name, Set<Permission> anyOf, Function<UUID, ? extends AbstractMockHttpServletRequestBuilder<?>> request) {

        public Action(String name, Permission needed, Function<UUID, ? extends AbstractMockHttpServletRequestBuilder<?>> request) {
            this(name, Set.of(needed), request);
        }
    }

    protected abstract List<Action> actions();

    /** What a person needs besides the roles to use the permissions, for example a current flat link; nothing by default. */
    protected void prepare(LoggedIn in) {}

    protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected void checkRoles(Set<Role> roles) throws Exception {
        Set<Permission> allowed = RolePermissions.of(roles);
        LoggedIn in = login.active(roles);
        prepare(in);
        int cells = 0;
        for (Action a : actions()) {
            int code = mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", in.bearer())).andReturn().getResponse().getStatus();
            if (a.anyOf().stream().anyMatch(allowed::contains)) {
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
    void anInvitedAdminHasOnlyTheRightsOfEveryone() throws Exception {
        var society = login.society();
        LoggedIn invited = login.login(login.member(society, Set.of(Role.SOCIETY_ADMIN), com.hsp.people.entity.MemberStatus.INVITED), "WEB");
        for (Action a : actions()) {
            int code = mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", invited.bearer())).andReturn().getResponse().getStatus();
            if (a.anyOf().contains(Permission.PROFILE_OWN)) {
                assertThat(code).as(a.name()).isNotIn(401, 403);
            } else {
                assertThat(code).as(a.name()).isEqualTo(403);
            }
        }
    }
}
