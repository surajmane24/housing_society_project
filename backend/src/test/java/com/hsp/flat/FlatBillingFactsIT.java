package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillableFlat;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** T-6: what billing may know about flats: occupancy, owners (primary first), deleted flats, who may see which bills from when. */
class FlatBillingFactsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired FlatBillingFacts facts;
    @Autowired TransactionTemplate tx;

    private Member person(LoggedIn admin, String name, Set<Role> roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, roles, MemberStatus.ACTIVE);
    }

    private String addOwner(FlatApi api, LoggedIn admin, String flat, Member m) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"2018-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated()), "$.link.linkId");
    }

    private void addTenant(FlatApi api, LoggedIn admin, String flat, Member m, String movedIn) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(m.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"" + movedIn + "\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated());
    }

    private <T> T inSociety(LoggedIn admin, java.util.function.Supplier<T> work) {
        return SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> work.get()));
    }

    @Test
    void occupancyOwnersAndLabelsMatchTheFlatList() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "FB");
        String ownerOccupied = api.flat(admin, wing, "101");
        String rented = api.flat(admin, wing, "102");
        String vacant = api.flat(admin, wing, "103");
        Member b = person(admin, "Bela Shah", Set.of(Role.OWNER));
        Member a = person(admin, "Asha Rao", Set.of(Role.OWNER));
        addOwner(api, admin, ownerOccupied, b);
        String second = addOwner(api, admin, ownerOccupied, a);
        // make the second the primary: primary comes first
        List<Integer> vs = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + ownerOccupied), "$.ownerHousehold.members[?(@.linkId=='" + second + "')].version");
        Integer v = vs.get(0);
        api.post(admin, "/api/v1/flats/" + ownerOccupied + "/links/" + second + "/primary", "{\"version\":" + v + "}")
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        addOwner(api, admin, rented, person(admin, "Cyrus Dalal", Set.of(Role.OWNER)));
        addTenant(api, admin, rented, person(admin, "Tara Iyer", Set.of(Role.TENANT)), "2023-01-01");
        List<BillableFlat> all = inSociety(admin, facts::billableFlats);
        assertThat(all).extracting(BillableFlat::label).containsExactly("FB-101", "FB-102", "FB-103");
        assertThat(all.get(0).occupancy()).isEqualTo(Occupancy.OWNER_OCCUPIED);
        assertThat(all.get(0).ownerNames()).containsExactly("Asha Rao", "Bela Shah");
        assertThat(all.get(1).occupancy()).isEqualTo(Occupancy.RENTED);
        assertThat(all.get(2).occupancy()).isEqualTo(Occupancy.VACANT);
        assertThat(all.get(2).ownerNames()).isEmpty();
        assertThat(all.get(0).area()).isEqualByComparingTo("850.00");
        // the flat list says the same
        assertThat(FlatApi.<String>read(api.get(admin, "/api/v1/flats?search=FB-102"), "$.items[0].occupancy")).isEqualTo("RENTED");
        // a deleted flat is absent from both
        api.delete(admin, "/api/v1/flats/" + vacant + "?version=" + api.flatVersion(admin, vacant))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNoContent());
        assertThat(inSociety(admin, facts::billableFlats)).extracting(BillableFlat::label).containsExactly("FB-101", "FB-102");
        assertThat(inSociety(admin, () -> facts.refs(List.of(UUID.fromString(vacant), UUID.fromString(ownerOccupied))))).containsOnlyKeys(UUID.fromString(ownerOccupied));
    }

    @Test
    void whoMaySeeWhichFlatAndFrom() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "FC");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        Member both = person(admin, "Dev Kapoor", Set.of(Role.OWNER));
        addOwner(api, admin, f1, both);
        addOwner(api, admin, f2, person(admin, "Esha Nair", Set.of(Role.OWNER)));
        addTenant(api, admin, f2, both, "2024-06-15");
        List<FlatBillingFacts.BillViewerLink> links = inSociety(admin, () -> facts.billViewerLinks(both.getId()));
        assertThat(links).hasSize(2);
        var owner = links.stream().filter(l -> l.relation() == LinkRelation.OWNER).findFirst().orElseThrow();
        var tenant = links.stream().filter(l -> l.relation() == LinkRelation.TENANT).findFirst().orElseThrow();
        assertThat(owner.label()).isEqualTo("FC-1");
        assertThat(owner.visibleFrom()).isEqualTo(LocalDate.of(2018, 1, 1)); // owner since: F-005 US-16 (it was null before)
        assertThat(tenant.label()).isEqualTo("FC-2");
        assertThat(tenant.visibleFrom()).isEqualTo(LocalDate.of(2024, 6, 15));
    }

    /** F-012.1 BR-5 b and AC-8.4: whose name may stand in a bank text, and when that changed last. */
    @Test
    void payersAndTheirLastChange() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String wing = api.wing(admin, "FP");
        String rented = api.flat(admin, wing, "1");
        String sold = api.flat(admin, wing, "2");
        String empty = api.flat(admin, wing, "3");
        addOwner(api, admin, rented, person(admin, "Gopal Kale", Set.of(Role.OWNER)));
        addTenant(api, admin, rented, person(admin, "Hema Sule", Set.of(Role.TENANT)), "2024-06-15");
        String seller = addOwner(api, admin, sold, person(admin, "Indra Modi", Set.of(Role.OWNER)));
        api.post(admin, "/api/v1/flats/" + sold + "/links/" + seller + "/end", "{\"date\":\"2024-08-01\",\"version\":0}").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        java.util.UUID r = java.util.UUID.fromString(rented);
        java.util.UUID so = java.util.UUID.fromString(sold);
        List<java.util.UUID> all = List.of(r, so, java.util.UUID.fromString(empty));

        java.util.Map<java.util.UUID, List<String>> names = inSociety(admin, facts::payerNames);
        assertThat(names).containsOnlyKeys(r);
        assertThat(names.get(r)).containsExactlyInAnyOrder("Gopal Kale", "Hema Sule");
        assertThat(inSociety(admin, () -> facts.lastOccupancyChange(all))).isEqualTo(java.util.Map.of(r, LocalDate.of(2024, 6, 15), so, LocalDate.of(2024, 8, 1)));

        // an owner whose "owner since" is not known (older records): the day he was entered is all there is, and it counts
        String buyer = addOwner(api, admin, sold, person(admin, "Jaya Lele", Set.of(Role.OWNER)));
        assertThat(inSociety(admin, () -> facts.lastOccupancyChange(List.of(so)))).isEqualTo(java.util.Map.of(so, LocalDate.of(2024, 8, 1)));
        com.hsp.common.testsupport.OwnerJdbc.template().update("update flat_link set moved_in_on = null where id = ?::uuid", buyer);
        assertThat(inSociety(admin, () -> facts.lastOccupancyChange(List.of(so)))).isEqualTo(java.util.Map.of(so, LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))));

        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        assertThat(inSociety(other, () -> facts.lastOccupancyChange(all))).isEmpty();
        assertThat(inSociety(other, facts::payerNames)).isEmpty();
    }
}
