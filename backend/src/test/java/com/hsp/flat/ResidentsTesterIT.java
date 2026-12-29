package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.SocietyTurn;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tester, F-003 slice B (T-19 to T-25): checks written from the requirements, not from the developer's notes. Every test makes its own
 * society. Covers: society B for every new endpoint, the access-loss list against what really happens on every kind of ending,
 * US-10 with unusual labels, two admins at once, date edges, decision D-1, the F-002 role rules, audit rows without numbers.
 */
class ResidentsTesterIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private FlatApi api() {
        return new FlatApi(mvc);
    }

    private String owners(String person, String since, long flatVersion) {
        return "{\"person\":" + person + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + flatVersion + "}";
    }

    private String addOwner(FlatApi api, LoggedIn admin, String flatId, Member m, String since) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", owners(FlatApi.existing(m.getId()), since, api.flatVersion(admin, flatId)))
                .andExpect(status().isCreated()), "$.link.linkId");
    }

    private void addTenancy(FlatApi api, LoggedIn admin, String flatId, Member... tenants) throws Exception {
        List<String> people = new ArrayList<>();
        for (Member t : tenants) {
            people.add(FlatApi.existing(t.getId()));
        }
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flatId) + "}").andExpect(status().isCreated());
    }

    private String addFamily(FlatApi api, LoggedIn admin, String flatId, String household, Member m) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"" + household + "\",\"person\":" + FlatApi.existing(m.getId())
                + ",\"familyRelation\":\"SPOUSE\",\"movedInOn\":\"2023-06-01\"}").andExpect(status().isCreated()), "$.link.linkId");
    }

    private Member person(LoggedIn admin, String name, Set<Role> roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, roles, MemberStatus.ACTIVE);
    }

    private Member legacy(LoggedIn admin, String name, Set<Role> roles, String label) {
        Member m = person(admin, name, roles);
        jdbc.update("update society_member set flat_label = ? where id = ?", label, m.getId());
        return m;
    }

    private String statusOf(Member m) {
        return jdbc.queryForObject("select status from society_member where id = ?", String.class, m.getId());
    }

    private String roles(Member m) {
        return jdbc.queryForObject("select array_to_string(roles, ',') from society_member where id = ?", String.class, m.getId());
    }

    private long version(Member m) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, m.getId());
    }

    private Set<UUID> deactivated(Member... all) {
        Set<UUID> out = new HashSet<>();
        for (Member m : all) {
            if (statusOf(m).equals("DEACTIVATED")) {
                out.add(m.getId());
            }
        }
        return out;
    }

    private Set<UUID> previewLosing(FlatApi api, LoggedIn admin, String flatId, String body) throws Exception {
        List<Map<String, Object>> list = FlatApi.readAny(api.post(admin, "/api/v1/flats/" + flatId + "/end-preview", body).andExpect(status().isOk()), "$.losingAccess");
        Set<UUID> out = new HashSet<>();
        for (Map<String, Object> row : list) {
            out.add(UUID.fromString((String) row.get("memberId")));
        }
        return out;
    }

    private int linkVersion(FlatApi api, LoggedIn admin, String flatId, String linkId) throws Exception {
        List<Integer> v = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$..members[?(@.linkId=='" + linkId + "')].version");
        if (v.isEmpty()) {
            v = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId + "/history"), "$.items[?(@.linkId=='" + linkId + "')].version");
        }
        return v.get(0);
    }

    private String memberLink(FlatApi api, LoggedIn admin, String flatId, String name) throws Exception {
        List<String> v = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$..members[?(@.name=='" + name + "')].linkId");
        return v.get(0);
    }

    // ---------------------------------------------------------------- the access-loss list against reality

    @Test
    void theEndPreviewNamesExactlyTheSamePeopleWhoLoseAccessOnATransfer() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "T1");
        String flat = api.flat(admin, wing, "1");
        String other = api.flat(admin, wing, "2");
        Member soleOwner = person(admin, "Sole Owner", Set.of(Role.OWNER));
        Member ownerWithOtherFlat = person(admin, "Owner Elsewhere", Set.of(Role.OWNER));
        Member treasurerOwner = person(admin, "Treasurer Owner", Set.of(Role.TREASURER, Role.OWNER));
        Member familyOnly = person(admin, "Family Only", Set.of(Role.FAMILY_MEMBER));
        Member familyElsewhere = person(admin, "Family Elsewhere", Set.of(Role.FAMILY_MEMBER));
        Member tenantHere = person(admin, "Tenant Here", Set.of(Role.TENANT));
        addOwner(api, admin, flat, soleOwner, "2018-01-01");
        addOwner(api, admin, flat, ownerWithOtherFlat, "2018-01-01");
        addOwner(api, admin, flat, treasurerOwner, "2018-01-01");
        addOwner(api, admin, other, ownerWithOtherFlat, "2019-01-01");
        addFamily(api, admin, flat, "OWNER", familyOnly);
        addFamily(api, admin, flat, "OWNER", familyElsewhere);
        addFamily(api, admin, other, "OWNER", familyElsewhere);
        addTenancy(api, admin, flat, tenantHere);
        Set<UUID> preview = previewLosing(api, admin, flat, "{\"scope\":\"OWNER_HOUSEHOLD\"}");
        assertThat(preview).containsExactlyInAnyOrder(soleOwner.getId(), familyOnly.getId());
        String body = "{\"date\":\"2024-03-15\",\"newOwners\":[" + FlatApi.newPerson("New Buyer", TestLogin.randomMobile().e164()) + "],\"primaryIndex\":0,\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}";
        api.post(admin, "/api/v1/flats/" + flat + "/transfer", body).andExpect(status().isOk());
        assertThat(deactivated(soleOwner, ownerWithOtherFlat, treasurerOwner, familyOnly, familyElsewhere, tenantHere)).isEqualTo(preview);
        assertThat(roles(ownerWithOtherFlat)).isEqualTo("OWNER");
        assertThat(roles(treasurerOwner)).isEqualTo("TREASURER");
        assertThat(roles(familyElsewhere)).isEqualTo("FAMILY_MEMBER");
        assertThat(roles(tenantHere)).isEqualTo("TENANT");
        assertThat(statusOf(treasurerOwner)).isEqualTo("ACTIVE");
    }

    @Test
    void aTransferToSomebodyWhoIsAlreadyAnOwnerOrFamilyOfTheOldHouseholdKeepsThemInAndNeverGives500() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "T2"), "1");
        Member seller = person(admin, "Seller", Set.of(Role.OWNER));
        Member son = person(admin, "Son Becomes Owner", Set.of(Role.FAMILY_MEMBER));
        addOwner(api, admin, flat, seller, "2010-01-01");
        addFamily(api, admin, flat, "OWNER", son);
        String body = "{\"date\":\"2024-03-15\",\"newOwners\":[" + FlatApi.existing(son.getId()) + "],\"primaryIndex\":0,\"flatVersion\":" + api.flatVersion(admin, flat) + "}";
        // the preview of the owner household names the son too, although he becomes the new owner on the same date
        Set<UUID> previewWithout = previewLosing(api, admin, flat, "{\"scope\":\"OWNER_HOUSEHOLD\"}");
        Set<UUID> preview = previewLosing(api, admin, flat, "{\"scope\":\"OWNER_HOUSEHOLD\",\"newOwnerIds\":[\"" + son.getId() + "\"]}");
        api.post(admin, "/api/v1/flats/" + flat + "/transfer", body).andExpect(status().isOk()).andExpect(jsonPath("$.ownerHousehold.members.length()").value(1))
                .andExpect(jsonPath("$.ownerHousehold.members[0].name").value("Son Becomes Owner")).andExpect(jsonPath("$.ownerHousehold.members[0].relation").value("OWNER"));
        assertThat(statusOf(son)).isEqualTo("ACTIVE");
        assertThat(roles(son)).isEqualTo("OWNER");
        assertThat(statusOf(seller)).isEqualTo("DEACTIVATED");
        assertThat(previewWithout).as("without the chosen new owners the son is listed").contains(son.getId());
        assertThat(preview).as("F-003/BUG-5 fixed: the son is the new owner, keeps access, and is not listed").doesNotContain(son.getId()).contains(seller.getId());
        assertThat(statusOf(son)).isEqualTo("ACTIVE");
        // a "sale" to the same current owner
        Member keeper = person(admin, "Keeps The Flat", Set.of(Role.OWNER));
        String flat2 = api.flat(admin, api.wing(admin, "T3"), "1");
        addOwner(api, admin, flat2, keeper, "2010-01-01");
        int code = api.post(admin, "/api/v1/flats/" + flat2 + "/transfer", "{\"date\":\"2024-03-15\",\"newOwners\":[" + FlatApi.existing(keeper.getId()) + "],\"primaryIndex\":0,\"flatVersion\":"
                + api.flatVersion(admin, flat2) + "}").andReturn().getResponse().getStatus();
        assertThat(code).as("transfer to the same person must be 200 or a clean 4xx, never 500").isLessThan(500);
        if (code == 200) {
            assertThat(statusOf(keeper)).isEqualTo("ACTIVE");
            assertThat(roles(keeper)).isEqualTo("OWNER");
        }
    }

    @Test
    void theEndPreviewMatchesRealityOnMoveOutSingleEndAndRemovalByMistake() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "P1");
        String flat = api.flat(admin, wing, "1");
        String flat2 = api.flat(admin, wing, "2");
        Member t1 = person(admin, "Tenant One", Set.of(Role.TENANT));
        Member t2 = person(admin, "Tenant Two", Set.of(Role.TENANT));
        Member tenantFam = person(admin, "Tenant Family", Set.of(Role.FAMILY_MEMBER));
        Member tenantAlsoOwner = person(admin, "Tenant Who Owns", Set.of(Role.TENANT, Role.OWNER));
        Member ownerHere = person(admin, "Owner Here", Set.of(Role.OWNER));
        addOwner(api, admin, flat, ownerHere, "2010-01-01");
        addOwner(api, admin, flat2, tenantAlsoOwner, "2010-01-01");
        addTenancy(api, admin, flat, t1, t2, tenantAlsoOwner);
        addFamily(api, admin, flat, "TENANT", tenantFam);
        Set<UUID> preview = previewLosing(api, admin, flat, "{\"scope\":\"TENANT_HOUSEHOLD\"}");
        assertThat(preview).containsExactlyInAnyOrder(t1.getId(), t2.getId(), tenantFam.getId());
        String tenancyId = FlatApi.read(api.get(admin, "/api/v1/flats/" + flat), "$.tenantHousehold.tenancyId");
        Integer tv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flat), "$.tenantHousehold.version");
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-07-01\",\"version\":" + tv + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy").value("OWNER_OCCUPIED")).andExpect(jsonPath("$.tenantHousehold").doesNotExist());
        assertThat(deactivated(t1, t2, tenantFam, tenantAlsoOwner, ownerHere)).isEqualTo(preview);
        assertThat(roles(tenantAlsoOwner)).isEqualTo("OWNER");
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-07-01\",\"version\":" + tv + "}").andExpect(status().is4xxClientError());

        // single link: ending one co-tenant of two keeps the tenancy; ending the last one moves the tenancy out
        String flat3 = api.flat(admin, wing, "3");
        Member a = person(admin, "Co Tenant A", Set.of(Role.TENANT));
        Member b = person(admin, "Co Tenant B", Set.of(Role.TENANT));
        Member fam = person(admin, "Family Of Tenants", Set.of(Role.FAMILY_MEMBER));
        addTenancy(api, admin, flat3, a, b);
        String famLink = addFamily(api, admin, flat3, "TENANT", fam);
        String bLink = memberLink(api, admin, flat3, "Co Tenant B");
        assertThat(previewLosing(api, admin, flat3, "{\"scope\":\"LINK\",\"linkId\":\"" + bLink + "\"}")).containsExactly(b.getId());
        api.post(admin, "/api/v1/flats/" + flat3 + "/links/" + bLink + "/end", "{\"date\":\"2024-08-01\",\"version\":" + linkVersion(api, admin, flat3, bLink) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantHousehold.members.length()").value(2));
        assertThat(deactivated(a, b, fam)).containsExactly(b.getId());
        assertThat(previewLosing(api, admin, flat3, "{\"scope\":\"REMOVE_LINK\",\"linkId\":\"" + famLink + "\"}")).containsExactly(fam.getId());
        api.delete(admin, "/api/v1/flats/" + flat3 + "/links/" + famLink + "?version=" + linkVersion(api, admin, flat3, famLink)).andExpect(status().isOk());
        assertThat(deactivated(a, b, fam)).containsExactlyInAnyOrder(b.getId(), fam.getId());
        String aId = memberLink(api, admin, flat3, "Co Tenant A");
        assertThat(previewLosing(api, admin, flat3, "{\"scope\":\"LINK\",\"linkId\":\"" + aId + "\"}")).containsExactly(a.getId());
        api.post(admin, "/api/v1/flats/" + flat3 + "/links/" + aId + "/end", "{\"date\":\"2024-09-01\",\"version\":" + linkVersion(api, admin, flat3, aId) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantHousehold").doesNotExist());
        assertThat(statusOf(a)).isEqualTo("DEACTIVATED");
        assertThat(jdbc.queryForObject("select count(*) from tenancy where flat_id = ? and moved_out_on is null and deleted_at is null", Integer.class, UUID.fromString(flat3))).isZero();
    }

    @Test
    void theLastLinkEndingKillsSessionsAtOnceAndAReactivatedPersonCanBeLinkedAgain() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "R1"), "1");
        Member o = person(admin, "Leaving Owner", Set.of(Role.OWNER));
        LoggedIn in = login.login(o, "WEB");
        LoggedIn inSecond = login.login(o, "MOBILE");
        String link = addOwner(api, admin, flat, o, "2015-01-01");
        api.get(in, "/api/v1/me").andExpect(status().isOk());
        api.get(in, "/api/v1/my-flats").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"2024-01-01\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isOk());
        api.get(in, "/api/v1/me").andExpect(status().isUnauthorized());
        api.get(inSecond, "/api/v1/my-flats").andExpect(status().isUnauthorized());
        api.get(admin, "/api/v1/people/" + o.getId()).andExpect(jsonPath("$.status").value("DEACTIVATED")).andExpect(jsonPath("$.residences[0].current").value(false))
                .andExpect(jsonPath("$.residences[0].movedOutOn").value("2024-01-01"));
        api.post(admin, "/api/v1/people/" + o.getId() + "/reactivate", "{\"version\":" + version(o) + "}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        api.post(admin, "/api/v1/flats/" + flat + "/owners", owners(FlatApi.existing(o.getId()), "2024-02-01", api.flatVersion(admin, flat))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REACTIVATION_NEEDED"));
        api.post(admin, "/api/v1/flats/" + flat + "/owners", owners("{\"memberId\":\"" + o.getId() + "\",\"reactivate\":true}", "2024-02-01", api.flatVersion(admin, flat)))
                .andExpect(status().isCreated());
        assertThat(statusOf(o)).isIn("ACTIVE", "INVITED");
        assertThat(roles(o)).isEqualTo("OWNER");
        api.get(in, "/api/v1/me").andExpect(status().isUnauthorized()); // the old session stays dead
        api.get(admin, "/api/v1/flats/" + flat + "/history").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].movedOutOn").value("2024-01-01"));
    }

    // ---------------------------------------------------------------- society B for every new endpoint

    @Test
    void societyBCannotReachOrChangeAnythingOfSocietyAThroughAnyNewEndpoint() throws Exception {
        FlatApi api = api();
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(a, api.wing(a, "S1"), "1");
        Member owner = person(a, "A Owner", Set.of(Role.OWNER));
        Member tenant = person(a, "A Tenant", Set.of(Role.TENANT));
        Member fam = person(a, "A Family", Set.of(Role.FAMILY_MEMBER));
        String ownerLink = addOwner(api, a, flat, owner, "2015-01-01");
        addTenancy(api, a, flat, tenant);
        String famLink = addFamily(api, a, flat, "OWNER", fam);
        String tenancy = FlatApi.read(api.get(a, "/api/v1/flats/" + flat), "$.tenantHousehold.tenancyId");
        String f = "/api/v1/flats/" + flat;
        String person = FlatApi.newPerson("Intruder One", TestLogin.randomMobile().e164());
        api.get(b, f).andExpect(status().isNotFound());
        api.get(b, f + "/history").andExpect(status().isNotFound());
        api.post(b, f + "/owners", owners(person, "2020-01-01", 0)).andExpect(status().isNotFound());
        api.post(b, f + "/transfer", "{\"date\":\"2024-01-01\",\"newOwners\":[" + person + "],\"primaryIndex\":0,\"flatVersion\":0}").andExpect(status().isNotFound());
        api.post(b, f + "/tenancy", "{\"tenants\":[" + person + "],\"primaryIndex\":0,\"movedInOn\":\"2024-01-01\",\"flatVersion\":0}").andExpect(status().isNotFound());
        api.put(b, f + "/tenancy/" + tenancy, "{\"policeVerification\":\"NOT_RECORDED\",\"version\":0}").andExpect(status().isNotFound());
        api.post(b, f + "/tenancy/" + tenancy + "/tenants", "{\"person\":" + person + ",\"movedInOn\":\"2024-01-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(b, f + "/tenancy/" + tenancy + "/move-out", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(b, f + "/family", "{\"household\":\"OWNER\",\"person\":" + person + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isNotFound());
        api.post(b, f + "/links/" + ownerLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(b, f + "/links/" + ownerLink + "/primary", "{\"version\":0}").andExpect(status().isNotFound());
        api.put(b, f + "/links/" + ownerLink + "/dates", "{\"movedInOn\":\"2020-01-01\",\"version\":0}").andExpect(status().isNotFound());
        api.delete(b, f + "/links/" + ownerLink + "?version=0").andExpect(status().isNotFound());
        api.post(b, f + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isNotFound());
        // B's own flat, but A's link or A's tenancy id in the path
        String bFlat = api.flat(b, api.wing(b, "S2"), "1");
        api.post(b, "/api/v1/flats/" + bFlat + "/links/" + ownerLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.delete(b, "/api/v1/flats/" + bFlat + "/links/" + famLink + "?version=0").andExpect(status().isNotFound());
        api.post(b, "/api/v1/flats/" + bFlat + "/tenancy/" + tenancy + "/move-out", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        Member bOwner = person(b, "B Owner", Set.of(Role.OWNER));
        addOwner(api, b, bFlat, bOwner, "2015-01-01");
        // A's person chosen for B's flat
        api.post(b, "/api/v1/flats/" + bFlat + "/owners", owners(FlatApi.existing(owner.getId()), "2020-01-01", api.flatVersion(b, bFlat))).andExpect(status().isNotFound());
        api.post(b, "/api/v1/flats/" + bFlat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(tenant.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2024-01-01\",\"flatVersion\":"
                + api.flatVersion(b, bFlat) + "}").andExpect(status().isNotFound());
        api.post(b, "/api/v1/flats/" + bFlat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(fam.getId()) + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isNotFound());
        LoggedIn bOwnerIn = login.login(bOwner, "WEB");
        api.get(bOwnerIn, "/api/v1/my-flats/" + flat).andExpect(status().isNotFound());
        api.post(bOwnerIn, "/api/v1/my-flats/" + flat + "/family", "{\"name\":\"Intruder Two\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"familyRelation\":\"SPOUSE\"}")
                .andExpect(status().isNotFound());
        api.post(bOwnerIn, "/api/v1/my-flats/" + bFlat + "/family/" + famLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.get(bOwnerIn, "/api/v1/my-flats").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].label").value("S2-1"));
        // proposals and lists of B show nothing of A
        Member legacy = legacy(a, "A Legacy Resident", Set.of(Role.OWNER), "S1-1");
        api.get(b, "/api/v1/flat-link-proposals?size=100").andExpect(jsonPath("$.items[?(@.name=='A Legacy Resident')]").isEmpty());
        api.post(b, "/api/v1/flat-link-proposals/confirm", "{\"items\":[{\"memberId\":\"" + legacy.getId() + "\",\"memberVersion\":0,\"flatId\":\"" + bFlat
                + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}]}").andExpect(status().isNotFound());
        api.get(b, "/api/v1/people?size=100").andExpect(jsonPath("$.items[?(@.name=='A Owner')]").isEmpty());
        api.get(b, "/api/v1/flats?search=Owner&size=100").andExpect(jsonPath("$.items[?(@.label=='S1-1')]").isEmpty());
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and moved_out_on is null and deleted_at is null", Integer.class, UUID.fromString(flat))).isEqualTo(3);
        assertThat(statusOf(owner)).isEqualTo("ACTIVE");
    }

    // ---------------------------------------------------------------- US-10 with unusual labels

    @Test
    void unusualOldLabelsGetNoWrongProposalAndNobodyIsLinkedWithoutTheAdminsWord() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wingA = api.wing(admin, "A");
        String a302 = api.flat(admin, wingA, "302");
        api.flat(admin, wingA, "S/4");
        String wingTower = api.wing(admin, "Tower1");
        String t12 = api.flat(admin, wingTower, "12");
        String zero = api.flat(admin, wingA, "0302");
        legacy(admin, "L Trailing Spaces", Set.of(Role.OWNER), "  A-302  ");
        legacy(admin, "L Mixed Case Slash", Set.of(Role.OWNER), "a/S/4");
        legacy(admin, "L Tower", Set.of(Role.OWNER), "TOWER1 / 12");
        legacy(admin, "L Zero", Set.of(Role.OWNER), "A-0302");
        List<String> unmatched = List.of("L Flat Word", "L Dot", "L En Dash", "L Nbsp", "L Wing Only", "L Underscore", "L Percent");
        legacy(admin, "L Flat Word", Set.of(Role.OWNER), "Flat 302, Wing A");
        legacy(admin, "L Dot", Set.of(Role.OWNER), "A.302");
        legacy(admin, "L En Dash", Set.of(Role.OWNER), "A–302");
        legacy(admin, "L Nbsp", Set.of(Role.OWNER), "A 302");
        legacy(admin, "L Wing Only", Set.of(Role.OWNER), "A");
        legacy(admin, "L Underscore", Set.of(Role.OWNER), "A_302");
        legacy(admin, "L Percent", Set.of(Role.OWNER), "%");
        Member noLabel = person(admin, "L No Label", Set.of(Role.TENANT));
        jdbc.update("update society_member set flat_label = null where id = ?", noLabel.getId());
        api.get(admin, "/api/v1/flat-link-proposals?size=100").andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.name=='L Trailing Spaces')].proposedFlat.id").value(a302))
                .andExpect(jsonPath("$.items[?(@.name=='L Mixed Case Slash')].proposedFlat.label").value("A-S/4"))
                .andExpect(jsonPath("$.items[?(@.name=='L Tower')].proposedFlat.id").value(t12))
                .andExpect(jsonPath("$.items[?(@.name=='L Zero')].proposedFlat.id").value(zero));
        for (String name : unmatched) {
            api.get(admin, "/api/v1/flat-link-proposals?size=100").andExpect(jsonPath("$.items[?(@.name=='" + name + "')].matchCount").value(Matchers.hasItem(0)));
        }
        api.get(admin, "/api/v1/flat-link-proposals?size=100").andExpect(jsonPath("$.items[?(@.name=='L No Label')].matchCount").value(Matchers.hasItem(0)));
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Integer.class, admin.society().getId())).isZero();
        api.get(admin, "/api/v1/people?linked=false&size=100").andExpect(jsonPath("$.totalItems").value(12));
        // a person without any label can still be linked by hand
        String items = "{\"memberId\":\"" + noLabel.getId() + "\",\"memberVersion\":" + version(noLabel) + ",\"flatId\":\"" + a302 + "\",\"relation\":\"TENANT\",\"household\":\"TENANT\"}";
        api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + items + "]}").andExpect(status().isOk());
        assertThat(roles(noLabel)).isEqualTo("TENANT");
    }

    @Test
    void theUpgradeNeverTakesAwayACommitteeRoleAndAnOldFamilyTenantHouseholdWorks() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "U"), "1");
        Member treasurerOwner = legacy(admin, "Treasurer Owner", Set.of(Role.TREASURER, Role.OWNER), "U-1");
        Member both = legacy(admin, "Owner And Tenant", Set.of(Role.OWNER, Role.TENANT), "U-1");
        Member tenantFam = legacy(admin, "Family Of Tenant", Set.of(Role.FAMILY_MEMBER), "U-1");
        LoggedIn treasurerIn = login.login(treasurerOwner, "WEB");
        String owner = "{\"memberId\":\"" + treasurerOwner.getId() + "\",\"memberVersion\":" + version(treasurerOwner) + ",\"flatId\":\"" + flat + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}";
        String ownerTwo = "{\"memberId\":\"" + both.getId() + "\",\"memberVersion\":" + version(both) + ",\"flatId\":\"" + flat + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}";
        // a family member put in a tenant household of a flat that has no tenancy: refused or a clean tenancy, nothing half-saved
        String famItem = "{\"memberId\":\"" + tenantFam.getId() + "\",\"memberVersion\":" + version(tenantFam) + ",\"flatId\":\"" + flat
                + "\",\"relation\":\"FAMILY\",\"household\":\"TENANT\",\"familyRelation\":\"SON\"}";
        int code = api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + owner + "," + ownerTwo + "," + famItem + "]}").andReturn().getResponse().getStatus();
        assertThat(code).isLessThan(500);
        if (code >= 400) {
            assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Integer.class, admin.society().getId())).as("all or nothing").isZero();
            api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + owner + "," + ownerTwo + "]}").andExpect(status().isOk());
        }
        assertThat(roles(treasurerOwner)).contains("TREASURER").contains("OWNER");
        api.get(treasurerIn, "/api/v1/me").andExpect(status().isOk());
        assertThat(roles(both)).isEqualTo("OWNER");
    }

    @Test
    void aDeactivatedPersonOfF002IsNeverBroughtBackByTheUpgrade() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "Y"), "1");
        Member gone = login.member(admin.society(), TestLogin.randomMobile(), "Deactivated Owner", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        jdbc.update("update society_member set flat_label = 'Y-1' where id = ?", gone.getId());
        int listed = api.get(admin, "/api/v1/flat-link-proposals?size=100").andReturn().getResponse().getStatus();
        assertThat(listed).isEqualTo(200);
        String items = "{\"memberId\":\"" + gone.getId() + "\",\"memberVersion\":" + version(gone) + ",\"flatId\":\"" + flat + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}";
        int code = api.post(admin, "/api/v1/flat-link-proposals/confirm", "{\"items\":[" + items + "]}").andReturn().getResponse().getStatus();
        assertThat(code).as("never a 500").isLessThan(500);
        // whatever the answer, a deactivated person does not get access back without the admin's confirmation (BR-11)
        assertThat(statusOf(gone)).as("F-003/BUG-8 if Active or Invited").isEqualTo("DEACTIVATED");
        api.get(login.login(gone, "WEB"), "/api/v1/me").andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- two admins at once

    private <T> List<T> parallel(List<Callable<T>> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> job : jobs) {
                futures.add(pool.submit(job));
            }
            List<T> out = new ArrayList<>();
            for (Future<T> f : futures) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void twoAdminsAddingThePrimaryOwnerOrATenancyAtTheSameTimeGetOneWinnerAndNeverA500() throws Exception {
        FlatApi api = api();
        LoggedIn admin1 = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn admin2 = login.active(admin1.society(), Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin1, api.wing(admin1, "K"), "1");
        long v = api.flatVersion(admin1, flat);
        List<Callable<Integer>> jobs = new ArrayList<>();
        for (LoggedIn who : List.of(admin1, admin2)) {
            jobs.add(() -> api.post(who, "/api/v1/flats/" + flat + "/owners", owners(FlatApi.newPerson("Race Owner", TestLogin.randomMobile().e164()), "2020-01-01", v))
                    .andReturn().getResponse().getStatus());
        }
        assertThat(parallel(jobs)).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and is_primary and moved_out_on is null", Integer.class, UUID.fromString(flat))).isEqualTo(1);
        long v2 = api.flatVersion(admin1, flat);
        List<Callable<Integer>> tenancyJobs = new ArrayList<>();
        for (LoggedIn who : List.of(admin1, admin2)) {
            tenancyJobs.add(() -> api.post(who, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.newPerson("Race Tenant", TestLogin.randomMobile().e164())
                    + "],\"primaryIndex\":0,\"movedInOn\":\"2024-01-01\",\"flatVersion\":" + v2 + "}").andReturn().getResponse().getStatus());
        }
        assertThat(parallel(tenancyJobs)).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("select count(*) from tenancy where flat_id = ? and moved_out_on is null and deleted_at is null", Integer.class, UUID.fromString(flat))).isEqualTo(1);
        String link = FlatApi.read(api.get(admin1, "/api/v1/flats/" + flat), "$.ownerHousehold.members[0].linkId");
        long lv = linkVersion(api, admin1, flat, link);
        List<Callable<Integer>> endJobs = new ArrayList<>();
        endJobs.add(() -> api.post(admin1, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"2024-05-01\",\"version\":" + lv + "}").andReturn().getResponse().getStatus());
        endJobs.add(() -> api.delete(admin2, "/api/v1/flats/" + flat + "/links/" + link + "?version=" + lv).andReturn().getResponse().getStatus());
        List<Integer> endCodes = parallel(endJobs);
        assertThat(endCodes).as("one wins, the other is told").noneMatch(c -> c >= 500);
        assertThat(endCodes).filteredOn(c -> c == 200).hasSize(1);
    }

    @Test
    void manyFamilyMembersAddedAtOnceNeverPassTheLimitOfTwenty() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "L"), "1");
        Member owner = person(admin, "Big Family Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner, "2015-01-01");
        Member coOwner = person(admin, "Big Family Co-Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, coOwner, "2015-01-01");
        // two owners share the 13 requests of the residents: one person may add ten a day (F-025 AC-12.8)
        List<LoggedIn> owners = List.of(login.login(owner, "WEB"), login.login(coOwner, "WEB"));
        List<Callable<Integer>> jobs = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            LoggedIn who = i % 2 == 0 ? owners.get(i / 2 % 2) : admin;
            String path = i % 2 == 0 ? "/api/v1/my-flats/" + flat + "/family" : "/api/v1/flats/" + flat + "/family";
            String body = i % 2 == 0
                    ? "{\"name\":\"Kin Person\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"familyRelation\":\"SON\"}"
                    : "{\"household\":\"OWNER\",\"person\":" + FlatApi.newPerson("Kin Person", TestLogin.randomMobile().e164()) + ",\"familyRelation\":\"SON\"}";
            jobs.add(() -> SocietyTurn.untilItsTurn(() -> api.post(who, path, body).andReturn().getResponse()));
        }
        List<Integer> codes = parallel(jobs);
        assertThat(codes).noneMatch(c -> c >= 500);
        assertThat(codes.stream().filter(c -> c == 201).count()).isEqualTo(20);
        assertThat(codes.stream().filter(c -> c == 409).count()).isEqualTo(6);
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and relation = 'FAMILY' and moved_out_on is null", Integer.class, UUID.fromString(flat))).isEqualTo(20);
    }

    // ---------------------------------------------------------------- dates

    @Test
    void dateEdgesOfMoveInMoveOutAndCorrection() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "D"), "1");
        LocalDate todayIst = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        String today = todayIst.toString();
        String tomorrow = todayIst.plusDays(1).toString();
        for (String bad : List.of("1949-12-31", tomorrow, "2026-02-30", "12/10/2026", "10-12-2026", "", "0000-00-00", "2024-1-5", "99999-01-01")) {
            api.post(admin, "/api/v1/flats/" + flat + "/owners", owners(FlatApi.newPerson("Date Test", TestLogin.randomMobile().e164()), bad, api.flatVersion(admin, flat)))
                    .andExpect(status().isBadRequest());
        }
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.newPerson("Date Test", TestLogin.randomMobile().e164()) + ",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isBadRequest());
        Member first = person(admin, "Since 1950", Set.of(Role.OWNER));
        String link = addOwner(api, admin, flat, first, "1950-01-01");
        Member second = person(admin, "Since Today", Set.of(Role.OWNER));
        addOwner(api, admin, flat, second, today);
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"1949-12-31\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"" + tomorrow + "\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/flats/" + flat + "/links/" + link + "/dates", "{\"movedInOn\":\"2020-01-01\",\"movedOutOn\":\"2019-01-01\",\"version\":" + linkVersion(api, admin, flat, link) + "}")
                .andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/flats/" + flat + "/links/" + link + "/dates", "{\"movedInOn\":\"" + tomorrow + "\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/flats/" + flat + "/links/" + link + "/dates", "{\"movedInOn\":\"2012-05-05\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerHousehold.members[?(@.linkId=='" + link + "')].movedInOn").value("2012-05-05"));
        // a current link cannot be given a move-out by a "correction": it is ended through the end action
        api.put(admin, "/api/v1/flats/" + flat + "/links/" + link + "/dates", "{\"movedInOn\":\"2012-05-05\",\"movedOutOn\":\"2012-05-05\",\"version\":" + linkVersion(api, admin, flat, link) + "}")
                .andExpect(status().isBadRequest());
        // the first owner is primary: a second owner exists, so he cannot just leave
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"2013-01-01\",\"version\":" + linkVersion(api, admin, flat, link) + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRIMARY_MUST_CHANGE"));
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + memberLink(api, admin, flat, "Since Today") + "/primary", "{\"version\":"
                + linkVersion(api, admin, flat, memberLink(api, admin, flat, "Since Today")) + "}").andExpect(status().isOk());
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"2013-01-01\",\"version\":" + linkVersion(api, admin, flat, link) + "}").andExpect(status().isOk());
        api.put(admin, "/api/v1/flats/" + flat + "/links/" + link + "/dates", "{\"movedInOn\":\"2012-05-05\",\"movedOutOn\":\"2012-05-05\",\"version\":" + linkVersion(api, admin, flat, link) + "}")
                .andExpect(status().isOk());
        api.get(admin, "/api/v1/flats/" + flat + "/history").andExpect(jsonPath("$.items[0].movedOutOn").value("2012-05-05"));
        assertThat(jdbc.queryForList("select detail::text from audit_log where society_id = ? and action = 'LINK_DATES_CORRECTED'", String.class, admin.society().getId())).hasSize(2)
                .anySatisfy(d -> assertThat(d).contains("2012-05-05").contains("1950-01-01"));
    }

    @Test
    void tenancyDateAndPoliceRulesGiveClientErrorsAndSaveNothing() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "E"), "1");
        long v = api.flatVersion(admin, flat);
        String person = FlatApi.newPerson("Tenant Dates", TestLogin.randomMobile().e164());
        String head = "{\"tenants\":[" + person + "],\"movedInOn\":\"2024-01-01\",";
        String tail = "\"flatVersion\":" + v + "}";
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"agreementStart\":\"2024-06-01\",\"agreementEnd\":\"2024-05-01\"," + tail).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"agreementStart\":\"2024-06-01\",\"agreementEnd\":\"2024-06-01\"," + tail).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"policeVerification\":\"NOT_RECORDED\",\"policeVerifiedOn\":\"2024-01-01\"," + tail).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"policeVerification\":\"DONE\",\"policeVerifiedOn\":\"2999-01-01\"," + tail).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[],\"movedInOn\":\"2024-01-01\"," + tail).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"primaryIndex\":3," + tail).andExpect(status().is4xxClientError());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", head + "\"policeVerification\":\"MAYBE\"," + tail).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from tenancy where flat_id = ?", Integer.class, UUID.fromString(flat))).isZero();
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ? and 'TENANT' = any(roles)", Integer.class, admin.society().getId())).isZero();
    }

    // ---------------------------------------------------------------- D-1

    @Test
    void decisionD1TheNeutralAnswerIsTheSameForEveryNumberExceptSomebodyOnThisFlat() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "N"), "1");
        String neighbourFlat = api.flat(admin, api.wing(admin, "O"), "1");
        Member owner = person(admin, "Neutral Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner, "2015-01-01");
        Member tenant = person(admin, "Neutral Tenant", Set.of(Role.TENANT));
        addTenancy(api, admin, flat, tenant);
        Member pastOwner = person(admin, "Past Owner Of This Flat", Set.of(Role.OWNER));
        Member neighbour = person(admin, "Neighbour", Set.of(Role.OWNER));
        Member invitedOnly = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.INVITED);
        Member deactivated = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        Member committee = person(admin, "Committee Person", Set.of(Role.COMMITTEE_MEMBER));
        Member foreigner = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        addOwner(api, admin, neighbourFlat, neighbour, "2015-01-01");
        String pastLink = addOwner(api, admin, flat, pastOwner, "2010-01-01");
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + pastLink + "/end", "{\"date\":\"2012-01-01\",\"version\":" + linkVersion(api, admin, flat, pastLink) + "}").andExpect(status().isOk());
        Member coOwner = person(admin, "Neutral Co-Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, coOwner, "2015-01-01");
        // two owners share the eight refused tries: one person has five a day (F-025 AC-12.8)
        LoggedIn ownerIn = login.login(owner, "WEB");
        LoggedIn coOwnerIn = login.login(coOwner, "WEB");
        String path = "/api/v1/my-flats/" + flat + "/family";
        String shape = null;
        for (Member m : List.of(neighbour, invitedOnly, deactivated, committee, foreigner, pastOwner)) {
            LoggedIn asks = List.of(neighbour, invitedOnly, deactivated).contains(m) ? ownerIn : coOwnerIn;
            String text = api.post(asks, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField(m.getPerson().getMobile().e164()) + "\"mobile\":\"" + m.getPerson().getMobile().e164() + "\",\"familyRelation\":\"SON\"}")
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE")).andReturn().getResponse().getContentAsString();
            String normal = text.replaceAll("\"(requestId|traceId|instance|timestamp)\":\"[^\"]*\"", "").replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "ID");
            if (shape == null) {
                shape = normal;
            } else {
                assertThat(normal).as("same body for every number").isEqualTo(shape);
            }
            assertThat(text).doesNotContain(m.getPerson().getName()).doesNotContain("existingPersonId").doesNotContain("existingName");
        }
        api.post(coOwnerIn, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField(tenant.getPerson().getMobile().e164()) + "\"mobile\":\"" + tenant.getPerson().getMobile().e164() + "\",\"familyRelation\":\"SON\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        String raw = owner.getPerson().getMobile().e164().substring(3);
        api.post(ownerIn, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField(raw) + "\"mobile\":\"" + raw + "\",\"familyRelation\":\"SON\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        api.post(ownerIn, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"familyRelation\":\"SON\"}").andExpect(status().isCreated());
        api.post(ownerIn, path, "{\"name\":\"Probe Person\",\"email\":\"t12345@example.in\",\"mobile\":\"12345\",\"familyRelation\":\"SON\"}").andExpect(status().isBadRequest());
        api.post(ownerIn, path, "{\"name\":\"=cmd|x\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"familyRelation\":\"SON\"}").andExpect(status().isBadRequest());
        api.post(ownerIn, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\"}").andExpect(status().isBadRequest());
        api.post(ownerIn, path, "{\"name\":\"Probe Person\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"familyRelation\":\"BOSS\"}").andExpect(status().isBadRequest());
    }

    @Test
    void myFlatShowsNothingAboutOtherHouseholdsInTheAnswerText() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "M"), "1");
        Member owner = person(admin, "Mine Owner", Set.of(Role.OWNER));
        Member coOwner = person(admin, "Mine Co Owner", Set.of(Role.OWNER));
        Member tenant = person(admin, "Mine Tenant", Set.of(Role.TENANT));
        Member tenantCo = person(admin, "Mine Co Tenant", Set.of(Role.TENANT));
        Member tenantFam = person(admin, "Mine Tenant Family", Set.of(Role.FAMILY_MEMBER));
        Member pastTenant = person(admin, "Mine Past Tenant", Set.of(Role.TENANT));
        addOwner(api, admin, flat, owner, "2015-01-01");
        addOwner(api, admin, flat, coOwner, "2015-01-01");
        addTenancy(api, admin, flat, tenant, tenantCo);
        addFamily(api, admin, flat, "TENANT", tenantFam);
        String tenancy = FlatApi.read(api.get(admin, "/api/v1/flats/" + flat), "$.tenantHousehold.tenancyId");
        LoggedIn ownerIn = login.login(owner, "WEB");
        LoggedIn tenantIn = login.login(tenant, "WEB");
        String forOwner = api.get(ownerIn, "/api/v1/my-flats/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String forTenant = api.get(tenantIn, "/api/v1/my-flats/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (Member hidden : List.of(tenantCo, tenantFam, pastTenant)) {
            assertThat(forOwner).doesNotContain(hidden.getPerson().getName()).doesNotContain(hidden.getPerson().getMobile().e164()).doesNotContain(hidden.getId().toString());
        }
        assertThat(forOwner).doesNotContain(tenant.getPerson().getMobile().e164()).contains("Mine Tenant");
        assertThat(forTenant).doesNotContain(coOwner.getPerson().getMobile().e164()).doesNotContain(owner.getPerson().getMobile().e164()).doesNotContain("Mine Co Owner")
                .doesNotContain(coOwner.getId().toString());
        assertThat(forTenant).contains(tenantCo.getPerson().getMobile().e164());
        LoggedIn tenantFamIn = login.login(tenantFam, "WEB");
        String forFamily = api.get(tenantFamIn, "/api/v1/my-flats/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(forFamily).doesNotContain(tenant.getPerson().getMobile().e164()).doesNotContain(tenantCo.getPerson().getMobile().e164())
                .doesNotContain(owner.getPerson().getMobile().e164()).doesNotContain(tenantFam.getPerson().getMobile().e164()).doesNotContain("Mine Co Owner");
        String list = api.get(ownerIn, "/api/v1/my-flats").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(list).doesNotContain("Mine Co Tenant").doesNotContain(tenantFam.getPerson().getMobile().e164());
        Integer tv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flat), "$.tenantHousehold.version");
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy/" + tenancy + "/move-out", "{\"date\":\"2025-01-01\",\"version\":" + tv + "}").andExpect(status().isOk());
        api.get(tenantIn, "/api/v1/my-flats/" + flat).andExpect(status().isUnauthorized());
        api.get(ownerIn, "/api/v1/my-flats/" + flat).andExpect(status().isOk()).andExpect(jsonPath("$.primaryTenantName").doesNotExist());
    }

    // ---------------------------------------------------------------- F-002 API changes (design 3.9)

    @Test
    void residentRolesCanNotBeSetByHandAnyMoreAndCommitteeRolesStayManual() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String mobile = TestLogin.randomMobile().e164();
        for (String bad : List.of("[\"OWNER\"]", "[\"TENANT\"]", "[\"FAMILY_MEMBER\"]", "[\"TREASURER\",\"OWNER\"]")) {
            api.post(admin, "/api/v1/people", "{\"name\":\"Hand Roles\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":" + bad + "}").andExpect(status().isBadRequest());
        }
        int code = api.post(admin, "/api/v1/people", "{\"name\":\"Hand Roles\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":[\"TREASURER\"],\"flatLabel\":\"A-1\"}").andReturn().getResponse().getStatus();
        assertThat(code).isIn(201, 400);
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ? and flat_label is not null", Integer.class, admin.society().getId())).isZero();
        String flat = api.flat(admin, api.wing(admin, "W"), "1");
        Member owner = person(admin, "Link Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner, "2015-01-01");
        api.put(admin, "/api/v1/people/" + owner.getId(), "{\"name\":\"Link Owner\",\"roles\":[\"TENANT\"],\"version\":" + version(owner) + "}").andExpect(status().isBadRequest());
        assertThat(roles(owner)).isEqualTo("OWNER");
        api.put(admin, "/api/v1/people/" + owner.getId(), "{\"name\":\"Link Owner\",\"roles\":[\"TREASURER\"],\"version\":" + version(owner) + "}").andExpect(status().isOk());
        assertThat(roles(owner)).contains("OWNER").contains("TREASURER");
        api.put(admin, "/api/v1/people/" + owner.getId(), "{\"name\":\"Link Owner\",\"roles\":[],\"version\":" + version(owner) + "}").andExpect(status().isOk());
        assertThat(roles(owner)).isEqualTo("OWNER");
        assertThat(statusOf(owner)).isEqualTo("ACTIVE");
        Member old = legacy(admin, "Legacy Tenant", Set.of(Role.TENANT), "W-1");
        api.put(admin, "/api/v1/people/" + old.getId(), "{\"name\":\"Legacy Tenant\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":" + version(old) + "}").andExpect(status().isOk());
        assertThat(roles(old)).contains("TENANT").contains("COMMITTEE_MEMBER");
        api.put(admin, "/api/v1/people/" + old.getId(), "{\"name\":\"Legacy Tenant\",\"roles\":[],\"version\":" + version(old) + "}").andExpect(status().isOk());
        assertThat(roles(old)).isEqualTo("TENANT");
        api.get(admin, "/api/v1/people?linked=false&size=100").andExpect(jsonPath("$.items[?(@.name=='Legacy Tenant')].legacyFlatLabel").value("W-1"));
    }

    // ---------------------------------------------------------------- audit rows never hold numbers

    @Test
    void noAuditRowOfAnyHouseholdActionHoldsAFullMobileNumber() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "Z"), "1");
        String mobile1 = TestLogin.randomMobile().e164();
        String mobile2 = TestLogin.randomMobile().e164();
        String mobile3 = TestLogin.randomMobile().e164();
        api.post(admin, "/api/v1/flats/" + flat + "/owners", owners(FlatApi.newPerson("Audit Owner", mobile1), "2015-01-01", api.flatVersion(admin, flat))).andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.newPerson("Audit Family", mobile2) + ",\"familyRelation\":\"SON\",\"movedInOn\":\"2023-06-01\"}").andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/transfer", "{\"date\":\"2024-03-15\",\"newOwners\":[" + FlatApi.newPerson("Audit Buyer", mobile3) + "],\"primaryIndex\":0,\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isOk());
        List<String> details = jdbc.queryForList("select coalesce(detail::text,'') || ' ' || coalesce(target_type,'') from audit_log where society_id = ?", String.class, admin.society().getId());
        assertThat(details).isNotEmpty();
        for (String d : details) {
            for (String m : List.of(mobile1, mobile2, mobile3)) {
                assertThat(d).doesNotContain(m).doesNotContain(m.substring(3));
            }
        }
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'LINK_ENDED'", Integer.class, admin.society().getId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'LINK_CREATED'", Integer.class, admin.society().getId())).isEqualTo(3);
    }
}
