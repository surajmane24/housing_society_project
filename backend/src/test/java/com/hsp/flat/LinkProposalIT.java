package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-003 US-10 (T-25): proposals from the old flat label, confirmation, nobody loses access (AC-10.1 to 10.5, trap 9). */
class LinkProposalIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private Member resident(LoggedIn admin, String name, Set<Role> roles, String label) {
        Member m = login.member(admin.society(), TestLogin.randomMobile(), name, roles, MemberStatus.ACTIVE);
        jdbc.update("update society_member set flat_label = ? where id = ?", label, m.getId());
        return m;
    }

    private long version(UUID memberId) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, memberId);
    }

    private String item(Member m, String flatId, String relation, String household) {
        return "{\"memberId\":\"" + m.getId() + "\",\"memberVersion\":" + version(m.getId()) + ",\"flatId\":\"" + flatId + "\",\"relation\":\"" + relation
                + "\",\"household\":\"" + household + "\"}";
    }

    @Test
    void labelsAreMatchedIgnoringCaseSpacesDashAndSlashAndAmbiguousOnesGetNoProposal() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingA = api.wing(admin, "A");
        String wingC = api.wing(admin, "C");
        String wingC3 = api.wing(admin, "C3");
        String wingB = api.wing(admin, "B");
        String a302 = api.flat(admin, wingA, "302");
        api.flat(admin, wingC3, "02");
        api.flat(admin, wingC, "302");
        String b101 = api.flat(admin, wingB, "101");
        resident(admin, "Spaced Owner", Set.of(Role.OWNER), "a 302");
        resident(admin, "Slash Tenant", Set.of(Role.TENANT), "B/101");
        resident(admin, "Dash Family", Set.of(Role.FAMILY_MEMBER), "b-101");
        resident(admin, "Both Roles", Set.of(Role.OWNER, Role.TENANT), "B101");
        resident(admin, "Ambiguous", Set.of(Role.OWNER), "C-3-02");
        resident(admin, "Nowhere", Set.of(Role.OWNER), "Zzz-9");
        resident(admin, "Committee Only", Set.of(Role.TREASURER), "A-302");
        api.get(admin, "/api/v1/flat-link-proposals?size=50").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(6))
                .andExpect(jsonPath("$.items[?(@.name=='Spaced Owner')].proposedFlat.id").value(a302))
                .andExpect(jsonPath("$.items[?(@.name=='Spaced Owner')].proposedRelation").value("OWNER"))
                .andExpect(jsonPath("$.items[?(@.name=='Slash Tenant')].proposedFlat.label").value("B-101"))
                .andExpect(jsonPath("$.items[?(@.name=='Slash Tenant')].proposedHousehold").value("TENANT"))
                .andExpect(jsonPath("$.items[?(@.name=='Dash Family')].proposedRelation").value("FAMILY"))
                .andExpect(jsonPath("$.items[?(@.name=='Dash Family')].proposedHousehold").value("OWNER"))
                .andExpect(jsonPath("$.items[?(@.name=='Both Roles')].proposedRelation").value("OWNER"))
                .andExpect(jsonPath("$.items[?(@.name=='Both Roles')].droppedRoles[0]").value("TENANT"))
                .andExpect(jsonPath("$.items[?(@.name=='Ambiguous')].proposedFlat[0]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.name=='Ambiguous')].matchCount").value(2))
                .andExpect(jsonPath("$.items[?(@.name=='Nowhere')].matchCount").value(0))
                .andExpect(jsonPath("$.items[?(@.name=='Nowhere')].legacyFlatLabel").value("Zzz-9"))
                .andExpect(jsonPath("$.items[?(@.name=='Committee Only')]").isEmpty())
                .andExpect(jsonPath("$.items[0].mobile").doesNotExist());
        assertThat(b101).isNotBlank();
    }

    @Test
    void confirmingKeepsStatusAndRolesCreatesLinksWithUnknownMoveInAndATenancyForTenants() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "P");
        String flat1 = api.flat(admin, wing, "1");
        String flat2 = api.flat(admin, wing, "2");
        Member owner = resident(admin, "Old Owner", Set.of(Role.OWNER), "P-1");
        Member family = resident(admin, "Old Family", Set.of(Role.FAMILY_MEMBER), "P-1");
        Member tenant = resident(admin, "Old Tenant", Set.of(Role.TENANT), "P-2");
        // AC-10.4: before the upgrade they log in with their roles
        for (Member m : List.of(owner, family, tenant)) {
            LoggedIn in = login.login(m, "WEB");
            api.get(in, "/api/v1/me").andExpect(status().isOk());
        }
        // the family member comes first in the request: the owner of the same batch is linked before him
        String body = "{\"items\":[" + item(family, flat1, "FAMILY", "OWNER") + "," + item(owner, flat1, "OWNER", "OWNER") + "," + item(tenant, flat2, "TENANT", "TENANT") + "]}";
        api.post(admin, "/api/v1/flat-link-proposals/confirm", body).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(3));
        assertThat(jdbc.queryForList("select moved_in_on::text from flat_link where society_id = ?", String.class, admin.society().getId())).hasSize(3).containsOnlyNulls();
        assertThat(jdbc.queryForObject("select count(*) from tenancy where flat_id = ? and moved_out_on is null and moved_in_on is not null and moved_in_on <= ?", Integer.class, UUID.fromString(flat2),
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")))).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and relation = 'OWNER' and is_primary", Integer.class, UUID.fromString(flat1))).isEqualTo(1);
        for (Member m : List.of(owner, family, tenant)) {
            assertThat(jdbc.queryForObject("select roles_follow_links from society_member where id = ?", Boolean.class, m.getId())).isTrue();
            assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, m.getId())).isEqualTo("ACTIVE");
        }
        assertThat(jdbc.queryForObject("select roles[1] from society_member where id = ?", String.class, tenant.getId())).isEqualTo("TENANT");
        assertThat(jdbc.queryForObject("select roles[1] from society_member where id = ?", String.class, family.getId())).isEqualTo("FAMILY_MEMBER");
        // the same sessions still work, and the audit has one row per link (AC-10.2)
        api.get(login.login(tenant, "WEB"), "/api/v1/my-flats").andExpect(jsonPath("$[0].label").value("P-2"));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'LINK_CREATED'", Integer.class, admin.society().getId())).isEqualTo(3);
        // they are no longer in the proposals and not in the "not linked" list; the old label is gone from the list (AC-10.3)
        api.get(admin, "/api/v1/flat-link-proposals").andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/people?linked=false").andExpect(jsonPath("$.items[?(@.name=='Old Owner')]").isEmpty());
        api.get(admin, "/api/v1/people/" + owner.getId()).andExpect(jsonPath("$.residences[0].movedInOn").doesNotExist()).andExpect(jsonPath("$.residences[0].movedInBefore").isNotEmpty());
        // linking him again is refused
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(owner, flat2, "OWNER", "OWNER") + "]}").andExpect(status().isConflict());
    }

    @Test
    void oneBadItemSavesNothingAndTheRequestIsChecked() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "Q"), "1");
        Member good = resident(admin, "Good One", Set.of(Role.OWNER), "Q-1");
        Member stale = resident(admin, "Stale One", Set.of(Role.OWNER), "Q-1");
        String staleItem = item(stale, flat, "OWNER", "OWNER").replace("\"memberVersion\":" + version(stale.getId()), "\"memberVersion\":99");
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(good, flat, "OWNER", "OWNER") + "," + staleItem + "]}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Integer.class, admin.society().getId())).isZero();
        assertThat(jdbc.queryForObject("select roles_follow_links from society_member where id = ?", Boolean.class, good.getId())).isFalse();
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[]}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(good, flat, "OWNER", "OWNER") + "," + item(good, flat, "OWNER", "OWNER") + "]}").andExpect(status().isConflict());
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(good, flat, "OWNER", "TENANT") + "]}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(good, UUID.randomUUID().toString(), "OWNER", "OWNER") + "]}").andExpect(status().isNotFound());
        String many = String.join(",", java.util.Collections.nCopies(201, item(good, flat, "OWNER", "OWNER")));
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + many + "]}").andExpect(status().isBadRequest());
        // a flat or a person of another society is a 404
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member foreigner = resident(other, "Foreign One", Set.of(Role.OWNER), "Q-1");
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + item(foreigner, flat, "OWNER", "OWNER") + "]}").andExpect(status().isNotFound());
        api.get(admin, "/api/v1/flat-link-proposals").andExpect(jsonPath("$.items[?(@.name=='Foreign One')]").isEmpty());
    }

    @Test
    void onlyTheSocietyAdminMayUseIt() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (Role role : List.of(Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn in = login.active(admin.society(), Set.of(role));
            api.get(in, "/api/v1/flat-link-proposals").andExpect(status().isForbidden());
            api.post(in, "/api/v1/flat-link-proposals/confirm", "{\"items\":[{\"memberId\":\"" + UUID.randomUUID() + "\",\"memberVersion\":0,\"flatId\":\"" + UUID.randomUUID()
                    + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}]}").andExpect(status().isForbidden());
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/flat-link-proposals")).andExpect(status().isUnauthorized());
    }
}
