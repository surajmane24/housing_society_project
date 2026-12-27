package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Security tester, F-003 slice B (round 2): own household only, neutral answers (D-1), sessions that end with the link (BR-11), mass
 * assignment on the resident family request, nothing of another household in the new fields. Every test makes its own societies.
 */
class SecuritySliceBIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private final FlatApi api() {
        return new FlatApi(mvc);
    }

    private Member person(LoggedIn admin, String name, Set<Role> roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, roles, MemberStatus.ACTIVE);
    }

    private String addOwner(FlatApi api, LoggedIn admin, String flat, Member m) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"2018-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated()), "$.link.linkId");
    }

    private void addTenant(FlatApi api, LoggedIn admin, String flat, Member m) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(m.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
    }

    private String adminFamily(FlatApi api, LoggedIn admin, String flat, String household, Member m) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"" + household + "\",\"person\":" + FlatApi.existing(m.getId())
                + ",\"familyRelation\":\"SPOUSE\",\"movedInOn\":\"2023-06-01\"}").andExpect(status().isCreated()), "$.link.linkId");
    }

    private String fam(String name, String mobile) {
        return "{\"name\":\"" + name + "\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"familyRelation\":\"SPOUSE\"}";
    }

    /** The answer without the fields that differ by request (ids of the request, times). */
    private Map<String, Object> neutral(String body) {
        Map<String, Object> m = new HashMap<>(JsonPath.read(body, "$"));
        m.keySet().removeIf(k -> k.equalsIgnoreCase("traceId") || k.equalsIgnoreCase("timestamp") || k.equalsIgnoreCase("requestId") || k.equalsIgnoreCase("instance"));
        return m;
    }

    private String sessionEnded(LoggedIn in) {
        return jdbc.queryForObject("select coalesce(end_reason,'-') from login_session where id = ?", String.class, in.sessionId());
    }

    // ---------------------------------------------------------------- focus 1 and 5: own household only, new fields

    @Test
    void aHouseholdSeesOnlyItselfAndTheNewFieldsCarryNothingOfOthers() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "W1");
        String flat1 = api.flat(admin, wing, "1");
        String flat2 = api.flat(admin, wing, "2");
        Member owner = person(admin, "Olive Owner", Set.of(Role.OWNER));
        Member ownerFam = person(admin, "Ozzy OwnerFamily", Set.of(Role.FAMILY_MEMBER));
        Member tenant = person(admin, "Tessa Tenant", Set.of(Role.TENANT));
        Member tenantFam = person(admin, "Tobby TenantFamily", Set.of(Role.FAMILY_MEMBER));
        Member neighbour = person(admin, "Nina Neighbour", Set.of(Role.OWNER));
        Member neighbourFam = person(admin, "Nigel NeighbourFamily", Set.of(Role.FAMILY_MEMBER));
        addOwner(api, admin, flat1, owner);
        addTenant(api, admin, flat1, tenant);
        adminFamily(api, admin, flat1, "OWNER", ownerFam);
        adminFamily(api, admin, flat1, "TENANT", tenantFam);
        addOwner(api, admin, flat2, neighbour);
        adminFamily(api, admin, flat2, "OWNER", neighbourFam);
        LoggedIn ownerIn = login.login(owner, "WEB");
        LoggedIn tenantIn = login.login(tenant, "WEB");
        LoggedIn tenantFamIn = login.login(tenantFam, "WEB");

        String ownerView = api.get(ownerIn, "/api/v1/my-flats/" + flat1).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String tenantView = api.get(tenantIn, "/api/v1/my-flats/" + flat1).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String famView = api.get(tenantFamIn, "/api/v1/my-flats/" + flat1).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // the owner household: owner and his family, never the tenant household or the neighbour
        assertThat(ownerView).contains("Olive Owner", "Ozzy OwnerFamily").doesNotContain("Tobby", "Nina", "Nigel");
        // the tenant gets only the NAME and MASKED number of the owner (design 3.5); not the owner's family
        assertThat(tenantView).contains("Tessa Tenant", "Tobby TenantFamily", "Olive Owner").doesNotContain("Ozzy", "Nina", "Nigel");
        assertThat(JsonPath.<java.util.List<String>>read(tenantView, "$.household[*].name")).containsExactlyInAnyOrder("Tessa Tenant", "Tobby TenantFamily");
        assertThat(famView).doesNotContain("Ozzy").doesNotContain("Nina");
        // no other full number anywhere in the tenant's answer (only his own household may show full numbers, and only to the head)
        for (Member other : new Member[] {owner, ownerFam, neighbour, neighbourFam}) {
            assertThat(tenantView).doesNotContain(other.getPerson().getMobile().e164());
        }
        assertThat(famView).doesNotContain(tenantFam.getPerson().getMobile().e164()); // a family member sees no full numbers at all
        assertThat(tenantView).contains(tenant.getPerson().getMobile().e164()); // head: own household in full (design)
        // the new fields: memberStatus and addedByName/addedOn are filled, addedByName is a person of the own society (the admin), memberStatus a plain status
        assertThat(JsonPath.<java.util.List<String>>read(ownerView, "$.household[*].memberStatus")).allMatch(s -> s.equals("ACTIVE") || s.equals("INVITED"));
        assertThat(JsonPath.<java.util.List<String>>read(ownerView, "$.household[*].addedByName")).containsOnly(admin.person().getName());
        // the neighbour's flat and the other household's links are not reachable by id
        api.get(ownerIn, "/api/v1/my-flats/" + flat2).andExpect(status().isNotFound());
        api.get(tenantIn, "/api/v1/my-flats").andExpect(jsonPath("$.length()").value(1));
        String ownerFamLink = JsonPath.<java.util.List<String>>read(ownerView, "$.household[?(@.name=='Ozzy OwnerFamily')].linkId").get(0);
        // the tenant (head of the other household) cannot end the owner household's family member; the family member cannot end anybody
        api.post(tenantIn, "/api/v1/my-flats/" + flat1 + "/family/" + ownerFamLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(tenantFamIn, "/api/v1/my-flats/" + flat1 + "/family/" + ownerFamLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isForbidden());
        api.post(tenantFamIn, "/api/v1/my-flats/" + flat1 + "/family", fam("Intruder Kid", TestLogin.randomMobile().e164())).andExpect(status().isForbidden());
        // the neighbour's owner cannot end a link of flat 1 through his own flat's path
        LoggedIn neighbourIn = login.login(neighbour, "WEB");
        api.post(neighbourIn, "/api/v1/my-flats/" + flat2 + "/family/" + ownerFamLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(neighbourIn, "/api/v1/my-flats/" + flat1 + "/family/" + ownerFamLink + "/end", "{\"date\":\"2024-06-01\",\"version\":0}").andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and moved_out_on is null", Integer.class, UUID.fromString(flat1))).isEqualTo(4);
        // a resident may not use the admin endpoints (the matrix test covers every role; here the end-preview the tenant would love to have)
        api.post(tenantIn, "/api/v1/flats/" + flat1 + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isForbidden());
        api.get(tenantIn, "/api/v1/flats/" + flat1).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- focus 3: D-1 neutral answers

    @Test
    void aResidentGetsTheSameAnswerForEveryNumberThatIsAlreadyInHsp() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "N1");
        String flat1 = api.flat(admin, wing, "1");
        String flat2 = api.flat(admin, wing, "2");
        Member owner = person(admin, "Olga Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat1, owner);
        Member neighbour = person(admin, "Neil Neighbour", Set.of(Role.OWNER));
        addOwner(api, admin, flat2, neighbour);
        LoggedIn ownerIn = login.login(owner, "WEB");
        var mSame = TestLogin.randomMobile();
        var mOther = TestLogin.randomMobile();
        var mDeact = TestLogin.randomMobile();
        var mInvited = TestLogin.randomMobile();
        var mCommittee = TestLogin.randomMobile();
        login.member(admin.society(), mDeact, "Gone Person", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        login.member(admin.society(), mInvited, "Pending Person", Set.of(Role.TENANT), MemberStatus.INVITED);
        login.member(admin.society(), mCommittee, "Committee Person", Set.of(Role.COMMITTEE_MEMBER), MemberStatus.ACTIVE);
        login.member(other.society(), mOther, "Other Society Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String url = "/api/v1/my-flats/" + flat1 + "/family";
        String[] numbers = {neighbour.getPerson().getMobile().e164(), mOther.e164(), mDeact.e164(), mInvited.e164(), mCommittee.e164()};
        api.post(ownerIn, url, fam("Fresh Person", TestLogin.randomMobile().e164())).andExpect(status().isCreated()); // an unused number works
        Map<String, Object> first = null;
        for (String n : numbers) {
            var r = api.post(ownerIn, url, fam("Probe Name", n)).andExpect(status().isConflict()).andReturn().getResponse();
            Map<String, Object> body = neutral(r.getContentAsString());
            assertThat(body.get("code")).isEqualTo("MOBILE_NOT_AVAILABLE");
            assertThat(r.getContentAsString()).doesNotContain(n.substring(3)).doesNotContain("Neil").doesNotContain("Gone Person").doesNotContain("Pending").doesNotContain("Committee Person").doesNotContain("Other Society");
            if (first == null) {
                first = body;
            }
            assertThat(body).isEqualTo(first);
        }
        // F-003/SEC-3, turned round by F-025 AC-12.8: D-1 still tells a registered number from a free one, but only five times a day (FamilyLimitIT)
        api.post(ownerIn, url, fam("Fresh Person", TestLogin.randomMobile().e164())).andExpect(status().isTooManyRequests());
    }

    @Test
    void aTenantCannotLearnWhoIsInTheOwnerHouseholdByTryingNumbers() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat1 = api.flat(admin, api.wing(admin, "G1"), "1");
        Member owner = person(admin, "Olga Owner", Set.of(Role.OWNER));
        Member ownerFam = person(admin, "Hidden Relative", Set.of(Role.FAMILY_MEMBER));
        Member tenant = person(admin, "Tim Tenant", Set.of(Role.TENANT));
        addOwner(api, admin, flat1, owner);
        addTenant(api, admin, flat1, tenant);
        adminFamily(api, admin, flat1, "OWNER", ownerFam);
        LoggedIn tenantIn = login.login(tenant, "WEB");
        // SEC-4: a number of the OWNER household gives the tenant the same answer as a stranger of the society
        api.post(tenantIn, "/api/v1/my-flats/" + flat1 + "/family", fam("Probe Name", ownerFam.getPerson().getMobile().e164()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
    }

    // ---------------------------------------------------------------- focus 4: another society gives a neutral not found

    @Test
    void anIdOfAnotherSocietyAnswersLikeAnIdThatDoesNotExist() throws Exception {
        FlatApi api = api();
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatB = api.flat(b, api.wing(b, "B1"), "1");
        Member inA = person(a, "Alpha Person", Set.of(Role.OWNER));
        String body = "{\"person\":" + FlatApi.existing(inA.getId()) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + api.flatVersion(b, flatB) + "}";
        String foreign = api.post(b, "/api/v1/flats/" + flatB + "/owners", body).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String missing = api.post(b, "/api/v1/flats/" + flatB + "/owners", body.replace(inA.getId().toString(), UUID.randomUUID().toString()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertThat(neutral(foreign)).isEqualTo(neutral(missing));
        assertThat(foreign).doesNotContain("Alpha");
        String flatA = api.flat(a, api.wing(a, "A1"), "1");
        String f1 = api.post(b, "/api/v1/flats/" + flatA + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        String f2 = api.post(b, "/api/v1/flats/" + UUID.randomUUID() + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertThat(neutral(f1)).isEqualTo(neutral(f2));
    }

    // ---------------------------------------------------------------- focus 2: BR-11, sessions end with the link

    @Test
    void aTransferEndsTheSessionsOfTheOldOwnerHouseholdAndKeepsThoseOfAPersonWhoStays() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "T1");
        String flat1 = api.flat(admin, wing, "1");
        String flat2 = api.flat(admin, wing, "2");
        Member oldOwner = person(admin, "Old Owner", Set.of(Role.OWNER));
        Member oldFamily = person(admin, "Old Family", Set.of(Role.FAMILY_MEMBER));
        Member twoFlats = person(admin, "Two Flats", Set.of(Role.OWNER));
        Member buyer = person(admin, "New Buyer", Set.of(Role.OWNER));
        addOwner(api, admin, flat1, oldOwner);
        addOwner(api, admin, flat1, twoFlats);
        addOwner(api, admin, flat2, twoFlats);
        adminFamily(api, admin, flat1, "OWNER", oldFamily);
        LoggedIn oldIn = login.login(oldOwner, "WEB");
        LoggedIn oldMobile = login.login(oldOwner, "MOBILE");
        LoggedIn famIn = login.login(oldFamily, "WEB");
        LoggedIn twoIn = login.login(twoFlats, "WEB");
        api.get(oldIn, "/api/v1/my-flats").andExpect(status().isOk());
        api.post(admin, "/api/v1/flats/" + flat1 + "/transfer", "{\"date\":\"2024-03-01\",\"newOwners\":[" + FlatApi.existing(buyer.getId()) + "],\"primaryIndex\":0,\"flatVersion\":"
                + api.flatVersion(admin, flat1) + "}").andExpect(status().isOk());
        // old tokens are dead on every device, at once
        api.get(oldIn, "/api/v1/my-flats").andExpect(status().isUnauthorized());
        api.get(oldMobile, "/api/v1/my-flats").andExpect(status().isUnauthorized());
        api.get(famIn, "/api/v1/my-flats").andExpect(status().isUnauthorized());
        assertThat(sessionEnded(oldIn)).isEqualTo("LAST_LINK_ENDED");
        assertThat(sessionEnded(oldMobile)).isEqualTo("LAST_LINK_ENDED");
        assertThat(sessionEnded(famIn)).isEqualTo("LAST_LINK_ENDED");
        // a person who still owns another flat keeps his session and now sees one flat
        api.get(twoIn, "/api/v1/my-flats").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        assertThat(sessionEnded(twoIn)).isEqualTo("-");
        // the old owner cannot ask for a renewal either: the token store ends with the session
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, oldOwner.getPersonId())).isZero();
        // and the old owner cannot start a new login: no access row
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, oldOwner.getId())).isEqualTo("DEACTIVATED");
        // an ended resident gets nothing from the admin's flat view of the old flat either (403, he has no role left)
        api.get(oldIn, "/api/v1/flats/" + flat1).andExpect(status().isUnauthorized());
    }

    @Test
    void aResidentEndingAFamilyMemberEndsThatPersonsSessionsAndNobodyElses() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "E1"), "1");
        Member owner = person(admin, "Own Er", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        String mob = TestLogin.randomMobile().e164();
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family", fam("Kid Member", mob)).andExpect(status().isCreated());
        UUID kidMember = jdbc.queryForObject("select m.id from society_member m join person p on p.id = m.person_id where p.mobile = ?", UUID.class, mob);
        UUID kidPerson = jdbc.queryForObject("select person_id from society_member where id = ?", UUID.class, kidMember);
        // the kid is Invited: he has no session yet; give him one as a login would
        String view = api.get(ownerIn, "/api/v1/my-flats/" + flat).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<String>>read(view, "$.household[?(@.name=='Kid Member')].memberStatus")).containsExactly("INVITED");
        String linkId = JsonPath.<java.util.List<String>>read(view, "$.household[?(@.name=='Kid Member')].linkId").get(0);
        int linkVersion = JsonPath.<java.util.List<Integer>>read(view, "$.household[?(@.name=='Kid Member')].version").get(0);
        jdbc.update("insert into login_session (id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at) select ?, ?, ?, society_id, 'WEB', now(), now(), now() + interval '1 day' from society_member where id = ?",
                UUID.randomUUID(), kidPerson, kidMember, kidMember);
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family/" + linkId + "/end", "{\"date\":\"" + java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")) + "\",\"version\":" + linkVersion + "}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, kidPerson)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from login_session where person_id = ? and ended_at is null", Integer.class, owner.getPersonId())).isEqualTo(1);
        api.get(ownerIn, "/api/v1/my-flats").andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- mass assignment on the resident family request

    @Test
    void extraFieldsOnTheResidentFamilyRequestChangeNothing() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "M1"), "1");
        Member owner = person(admin, "Mass Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        String mob = TestLogin.randomMobile().e164();
        String body = "{\"name\":\"Evil Kid\"," + TestPeople.emailField(mob) + "\"mobile\":\"" + mob + "\",\"familyRelation\":\"SPOUSE\",\"roles\":[\"SOCIETY_ADMIN\",\"OWNER\"],\"role\":\"SOCIETY_ADMIN\","
                + "\"status\":\"ACTIVE\",\"memberStatus\":\"ACTIVE\",\"societyId\":\"" + other.society().getId() + "\",\"household\":\"TENANT\",\"relation\":\"OWNER\","
                + "\"primary\":true,\"addedByMemberId\":\"" + UUID.randomUUID() + "\",\"addedByName\":\"The Chairman\",\"memberId\":\"" + other.member().getId() + "\",\"reactivate\":true}";
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family", body).andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("select m.roles::text as roles, m.status, m.society_id from society_member m join person p on p.id = m.person_id where p.mobile = ?", mob);
        assertThat(row.get("roles").toString()).isEqualTo("{FAMILY_MEMBER}");
        assertThat(row.get("status")).isEqualTo("INVITED");
        assertThat(row.get("society_id")).isEqualTo(admin.society().getId());
        Map<String, Object> link = jdbc.queryForMap("select household, relation, is_primary, added_by_member_id from flat_link l join society_member m on m.id = l.member_id join person p on p.id = m.person_id where p.mobile = ?", mob);
        assertThat(link.get("household")).isEqualTo("OWNER");
        assertThat(link.get("relation")).isEqualTo("FAMILY");
        assertThat(link.get("is_primary")).isEqualTo(false);
        assertThat(link.get("added_by_member_id")).isEqualTo(owner.getId());
        // the other society gained nobody
        assertThat(jdbc.queryForObject("select count(*) from society_member where society_id = ?", Integer.class, other.society().getId())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- O-F3-4: SEC-26 on the flat search

    @Test
    void aCommitteeMemberCannotFindAFlatByAFullNumberButTheAdminCan() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        String flat = api.flat(admin, api.wing(admin, "Q1"), "1");
        Member owner = person(admin, "Query Owner", Set.of(Role.OWNER));
        addOwner(api, admin, flat, owner);
        String full = owner.getPerson().getMobile().e164();
        String national = full.substring(3);
        api.get(committee, "/api/v1/flats?search=" + java.net.URLEncoder.encode(full, "UTF-8")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
        api.get(committee, "/api/v1/flats?search=" + national).andExpect(jsonPath("$.items.length()").value(0));
        api.get(admin, "/api/v1/flats?search=" + national).andExpect(jsonPath("$.items.length()").value(1));
        String details = api.get(committee, "/api/v1/flats/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(details).doesNotContain(national);
    }
}
