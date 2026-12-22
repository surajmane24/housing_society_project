package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.flat.service.FlatRecipients.FlatLinkFact;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-010 BUG-7 (AC-1.6): the batched link reads of the expansion ({@link FlatRecipients#currentLinks} and
 * {@link FlatBillingFacts#billViewerLinks(java.util.Collection)}) now read the link table alone and add flats, wings and tenancies by
 * id. Written test first against the joined queries: the answer is the same as before and the same as the one-member read: Owner with
 * "since", Tenant with his own date or the tenancy's date, family and ended links left out, a deleted flat or wing gives nothing, a
 * person of another society is not there.
 */
class FlatLinkRowsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired FlatBillingFacts facts;
    @Autowired FlatRecipients recipients;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private Member person(LoggedIn admin, String name, Role role) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(role), MemberStatus.ACTIVE);
    }

    private void addOwner(FlatApi api, LoggedIn admin, String flat, Member m, String since) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(MockMvcResultMatchers.status().isCreated());
    }

    private void addTenant(FlatApi api, LoggedIn admin, String flat, Member m, String movedIn) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(m.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"" + movedIn
                + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(MockMvcResultMatchers.status().isCreated());
    }

    private void addFamily(FlatApi api, LoggedIn admin, String flat, Member m) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(m.getId()) + ",\"familyRelation\":\"SPOUSE\"}")
                .andExpect(MockMvcResultMatchers.status().isCreated());
    }

    private <T> T in(LoggedIn admin, Supplier<T> work) {
        return SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> work.get()));
    }

    @Test
    void theBatchedLinkReadsGiveTheSameAnswerAsTheJoinedOnes() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        String code = "LR" + UUID.randomUUID().toString().substring(0, 3).toUpperCase();
        String wing = api.wing(admin, code);
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String f3 = api.flat(admin, wing, "3");
        Member olga = person(admin, "Olga Owner", Role.OWNER); // owner of 1 since 2019, tenant of 2
        Member tom = person(admin, "Tom Tenant", Role.TENANT); // tenant of 1, his link has no own date: the tenancy's date
        Member fay = person(admin, "Fay Family", Role.OWNER); // family of 1 (never a viewer), owner of 3 (flat deleted below)
        Member eli = person(admin, "Eli Ended", Role.OWNER); // owner of 2, link ended
        Member pat = person(admin, "Pat Owner", Role.OWNER); // owner of 2
        addOwner(api, admin, f1, olga, "2019-04-01");
        addTenant(api, admin, f1, tom, "2024-02-10");
        addFamily(api, admin, f1, fay);
        addOwner(api, admin, f2, pat, "2018-01-01");
        addOwner(api, admin, f2, eli, "2018-01-01");
        addTenant(api, admin, f2, olga, "2025-07-01");
        addOwner(api, admin, f3, fay, "2020-01-01");
        owner.update("update flat_link set moved_in_on = null where member_id = ? and flat_id = ?::uuid", tom.getId(), f1);
        owner.update("update flat_link set moved_out_on = date '2025-01-01', end_reason = 'TRANSFER' where member_id = ? and flat_id = ?::uuid", eli.getId(), f2);
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String otherFlat = api.flat(other, api.wing(other, "OX"), "9");
        Member stranger = person(other, "Sam Stranger", Role.OWNER);
        addOwner(api, other, otherFlat, stranger, "2018-01-01");

        List<UUID> members = List.of(olga.getId(), tom.getId(), fay.getId(), eli.getId(), pat.getId(), stranger.getId());
        // the same as the one-member read of the screens, for everyone
        Map<UUID, List<BillViewerLink>> before = in(admin, () -> facts.billViewerLinks(members));
        for (UUID m : members.subList(0, 5)) {
            assertThat(new HashSet<>(before.getOrDefault(m, List.of()))).as(m.toString()).isEqualTo(new HashSet<>(in(admin, () -> facts.billViewerLinks(m))));
        }
        assertThat(before.get(fay.getId())).containsExactly(new BillViewerLink(UUID.fromString(f3), code + "-3", LinkRelation.OWNER, LocalDate.of(2020, 1, 1)));

        // a deleted flat gives no link (set-up shortcut: the screens refuse to delete a flat with people)
        owner.update("update flat set deleted_at = now(), deleted_by = 'test' where id = ?::uuid", f3);
        Map<UUID, List<BillViewerLink>> batch = in(admin, () -> facts.billViewerLinks(members));

        assertThat(batch).containsOnlyKeys(olga.getId(), tom.getId(), pat.getId());
        assertThat(new HashSet<>(batch.get(olga.getId()))).containsExactlyInAnyOrder(
                new BillViewerLink(UUID.fromString(f1), code + "-1", LinkRelation.OWNER, LocalDate.of(2019, 4, 1)),
                new BillViewerLink(UUID.fromString(f2), code + "-2", LinkRelation.TENANT, LocalDate.of(2025, 7, 1)));
        assertThat(batch.get(tom.getId())).containsExactly(new BillViewerLink(UUID.fromString(f1), code + "-1", LinkRelation.TENANT, LocalDate.of(2024, 2, 10)));
        assertThat(batch.get(pat.getId())).containsExactly(new BillViewerLink(UUID.fromString(f2), code + "-2", LinkRelation.OWNER, LocalDate.of(2018, 1, 1)));

        // the current links of flats, of the asked relations only; a deleted flat gives none
        Set<LinkRelation> ownersTenants = EnumSet.of(LinkRelation.OWNER, LinkRelation.TENANT);
        List<UUID> flats = List.of(UUID.fromString(f1), UUID.fromString(f2), UUID.fromString(f3), UUID.fromString(otherFlat));
        assertThat(new HashSet<>(in(admin, () -> recipients.currentLinks(flats, ownersTenants)))).containsExactlyInAnyOrder(
                new FlatLinkFact(UUID.fromString(f1), olga.getId(), LinkRelation.OWNER, LocalDate.of(2019, 4, 1)),
                new FlatLinkFact(UUID.fromString(f1), tom.getId(), LinkRelation.TENANT, LocalDate.of(2024, 2, 10)),
                new FlatLinkFact(UUID.fromString(f2), pat.getId(), LinkRelation.OWNER, LocalDate.of(2018, 1, 1)),
                new FlatLinkFact(UUID.fromString(f2), olga.getId(), LinkRelation.TENANT, LocalDate.of(2025, 7, 1)));
        assertThat(in(admin, () -> recipients.currentLinks(flats, EnumSet.of(LinkRelation.FAMILY))))
                .extracting(FlatLinkFact::memberId).containsExactly(fay.getId());

        // a deleted wing: its flats give no viewer link (as the join with the wing gave)
        owner.update("update wing set deleted_at = now(), deleted_by = 'test' where id = ?::uuid", wing);
        assertThat(in(admin, () -> facts.billViewerLinks(members))).isEmpty();
    }
}
