package com.hsp.flat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.FlatLink;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.flat.repository.FlatRepository;
import com.hsp.flat.repository.TenancyRepository;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillViewerLink;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.flat.service.FlatRecipients.FlatLinkFact;
import com.hsp.flat.service.FlatRecipients.FlatMember;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import jakarta.persistence.Column;
import jakarta.persistence.EntityManager;
import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SECURITY TESTER (F-010 short SEC-7 check, BUG-7 code paths). The one-table link reads of the expansion and of SEC-7
 * ({@code FlatLinkRepository.findCurrentOfFlatIds}, {@code findCurrentLinkRowsOfMembers}, {@code findCurrentLinksBetween},
 * {@code FlatRepository.findLiveIds}, {@code findLabelRows}, {@code TenancyRepository.findMoveInDates} and the three service methods
 * over them) run as {@code hsp_app}, the row-level security role of the application: (1) they never return a row of another society,
 * also when the caller hands them ids of that society, and they return nothing when no society is bound; (2) a link removed by mistake
 * (soft-deleted, and its tenancy with it) never counts, through the screens' own API; (3) the read-only copies {@code FlatLink.flatId}
 * and {@code tenancyId} cannot be written through the entity, neither on update nor on insert.
 */
class LinkReadsSecurityTesterIT extends AbstractIntegrationTest {

    private static final Set<LinkRelation> OWNER_TENANT = EnumSet.of(LinkRelation.OWNER, LinkRelation.TENANT);

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired FlatBillingFacts facts;
    @Autowired FlatRecipients recipients;
    @Autowired FlatLinkRepository links;
    @Autowired FlatRepository flatRepo;
    @Autowired TenancyRepository tenancyRepo;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** One society: a wing, one flat, an owner and a tenant (with a tenancy). */
    private record World(LoggedIn admin, UUID flat, Member ownerM, Member tenantM, UUID tenancy) {}

    private World world(FlatApi api, String code) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, code);
        String flat = api.flat(admin, wing, "1");
        Member o = login.member(admin.society(), TestLogin.randomMobile(), "Own " + code, Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member t = login.member(admin.society(), TestLogin.randomMobile(), "Ten " + code, Set.of(Role.TENANT), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(o.getId()) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(t.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2025-03-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
        UUID tenancy = owner.queryForObject("select tenancy_id from flat_link where member_id = ? and flat_id = ?::uuid", UUID.class, t.getId(), flat);
        return new World(admin, UUID.fromString(flat), o, t, tenancy);
    }

    private <T> T in(UUID society, Supplier<T> work) {
        return SocietyContext.runAs(society, () -> tx.execute(s -> work.get()));
    }

    /** Fail closed: no society bound gives no row, or the call is refused. */
    private <T> boolean noRowsWithoutSociety(Supplier<? extends java.util.Collection<T>> work) {
        try {
            return tx.execute(s -> work.get()).isEmpty();
        } catch (RuntimeException refused) {
            return true;
        }
    }

    @Test
    void theOneTableReadsNeverLeaveTheBoundSocietyEvenWithForeignIds() throws Exception {
        FlatApi api = new FlatApi(mvc);
        World a = world(api, "SA" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
        World b = world(api, "SB" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
        UUID sa = a.admin().society().getId();
        List<UUID> bothFlats = List.of(a.flat(), b.flat());
        List<UUID> bothMembers = List.of(a.ownerM().getId(), a.tenantM().getId(), b.ownerM().getId(), b.tenantM().getId());
        List<UUID> bothTenancies = List.of(a.tenancy(), b.tenancy());

        // repository level, as hsp_app with society A bound, asked with the ids of both societies
        assertThat(in(sa, () -> links.findCurrentOfFlatIds(bothFlats)).stream().map(FlatLink::getMemberId).toList())
                .containsExactlyInAnyOrder(a.ownerM().getId(), a.tenantM().getId());
        assertThat(in(sa, () -> links.findCurrentLinkRowsOfMembers(bothMembers, OWNER_TENANT)).stream().map(FlatLinkRepository.MemberLinkRow::getFlatId).toList())
                .containsOnly(a.flat()).hasSize(2);
        assertThat(in(sa, () -> links.findCurrentLinksBetween(bothFlats, bothMembers)).stream().map(FlatLinkRepository.CurrentLinkRow::getFlatId).toList())
                .containsOnly(a.flat()).hasSize(2);
        assertThat(in(sa, () -> flatRepo.findLiveIds(bothFlats))).containsExactly(a.flat());
        assertThat(in(sa, () -> flatRepo.findLabelRows(bothFlats)).stream().map(FlatRepository.FlatLabelRow::getId).toList()).containsExactly(a.flat());
        assertThat(in(sa, () -> tenancyRepo.findMoveInDates(bothTenancies)).stream().map(TenancyRepository.TenancyDateRow::getId).toList())
                .containsExactly(a.tenancy());
        // a foreign id alone gives nothing at all
        assertThat(in(sa, () -> links.findCurrentOfFlatIds(List.of(b.flat())))).isEmpty();
        assertThat(in(sa, () -> links.findCurrentLinkRowsOfMembers(List.of(b.ownerM().getId(), b.tenantM().getId()), OWNER_TENANT))).isEmpty();
        assertThat(in(sa, () -> links.findCurrentLinksBetween(List.of(b.flat()), List.of(b.ownerM().getId())))).isEmpty();
        assertThat(in(sa, () -> tenancyRepo.findMoveInDates(List.of(b.tenancy())))).isEmpty();

        // service level (what the expansion and SEC-7 call)
        assertThat(in(sa, () -> recipients.currentLinks(bothFlats, OWNER_TENANT))).extracting(FlatLinkFact::flatId).containsOnly(a.flat()).hasSize(2);
        Map<UUID, List<BillViewerLink>> viewers = in(sa, () -> facts.billViewerLinks(bothMembers));
        assertThat(viewers).containsOnlyKeys(a.ownerM().getId(), a.tenantM().getId());
        assertThat(viewers.values().stream().flatMap(List::stream).map(BillViewerLink::flatId)).containsOnly(a.flat());
        Map<FlatMember, Set<LinkRelation>> between = in(sa, () -> recipients.currentRelationsBetween(bothFlats, bothMembers));
        assertThat(between).containsOnlyKeys(new FlatMember(a.flat(), a.ownerM().getId()), new FlatMember(a.flat(), a.tenantM().getId()));

        // the other way round
        UUID sb = b.admin().society().getId();
        assertThat(in(sb, () -> recipients.currentRelationsBetween(bothFlats, bothMembers)))
                .containsOnlyKeys(new FlatMember(b.flat(), b.ownerM().getId()), new FlatMember(b.flat(), b.tenantM().getId()));
        assertThat(in(sb, () -> facts.billViewerLinks(bothMembers))).containsOnlyKeys(b.ownerM().getId(), b.tenantM().getId());

        // no society bound: fail closed
        assertThat(noRowsWithoutSociety(() -> links.findCurrentOfFlatIds(bothFlats))).isTrue();
        assertThat(noRowsWithoutSociety(() -> links.findCurrentLinkRowsOfMembers(bothMembers, OWNER_TENANT))).isTrue();
        assertThat(noRowsWithoutSociety(() -> links.findCurrentLinksBetween(bothFlats, bothMembers))).isTrue();
        assertThat(noRowsWithoutSociety(() -> flatRepo.findLiveIds(bothFlats))).isTrue();
        assertThat(noRowsWithoutSociety(() -> flatRepo.findLabelRows(bothFlats))).isTrue();
        assertThat(noRowsWithoutSociety(() -> tenancyRepo.findMoveInDates(bothTenancies))).isTrue();
    }

    @Test
    void aLinkRemovedByMistakeAndItsTenancyNeverCount() throws Exception {
        FlatApi api = new FlatApi(mvc);
        World a = world(api, "SD" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
        UUID sa = a.admin().society().getId();
        List<UUID> flats = List.of(a.flat());
        List<UUID> members = List.of(a.ownerM().getId(), a.tenantM().getId());
        assertThat(in(sa, () -> recipients.currentRelationsBetween(flats, members))).hasSize(2);

        // the screens' own "removed by mistake" for the only tenant: the link and (as it has no link left) the tenancy are soft-deleted
        Map<String, Object> link = owner.queryForMap("select id, version from flat_link where member_id = ? and flat_id = ?", a.tenantM().getId(), a.flat());
        api.delete(a.admin(), "/api/v1/flats/" + a.flat() + "/links/" + link.get("id") + "?version=" + link.get("version")).andExpect(status().isOk());
        assertThat(owner.queryForObject("select deleted_at is not null from flat_link where id = ?", Boolean.class, link.get("id"))).isTrue();
        assertThat(owner.queryForObject("select deleted_at is not null from tenancy where id = ?", Boolean.class, a.tenancy())).isTrue();
        assertThat(owner.queryForObject("select moved_out_on is null from flat_link where id = ?", Boolean.class, link.get("id")))
                .as("the row itself is still 'current' by date: only the soft delete hides it").isTrue();

        assertThat(in(sa, () -> links.findCurrentOfFlatIds(flats))).extracting(FlatLink::getMemberId).containsExactly(a.ownerM().getId());
        assertThat(in(sa, () -> links.findCurrentLinkRowsOfMembers(members, OWNER_TENANT))).extracting(FlatLinkRepository.MemberLinkRow::getMemberId)
                .containsExactly(a.ownerM().getId());
        assertThat(in(sa, () -> tenancyRepo.findMoveInDates(List.of(a.tenancy())))).isEmpty();
        assertThat(in(sa, () -> recipients.currentLinks(flats, OWNER_TENANT))).extracting(FlatLinkFact::memberId).containsExactly(a.ownerM().getId());
        assertThat(in(sa, () -> facts.billViewerLinks(members))).containsOnlyKeys(a.ownerM().getId());
        assertThat(in(sa, () -> recipients.currentRelationsBetween(flats, members))).as("SEC-7: the removed tenant has no link to send by")
                .containsOnlyKeys(new FlatMember(a.flat(), a.ownerM().getId()));
    }

    /**
     * Soft-deleted flat, wing or tenancy UNDER A STILL-CURRENT LINK. Not reachable through the API (a flat with any link history cannot
     * be deleted, a wing only without live flats, a tenancy only when no live link of it is left: {@code LinkCommandService.removeByMistake});
     * set up here by SQL as the owner role to see how the reads behave. Recorded:
     * <ul>
     * <li>deleted flat: no read counts the links (expansion, viewer links, SEC-7);</li>
     * <li>deleted wing: viewer links give nothing; the candidates and SEC-7 still count the links (the candidates did so before BUG-7
     * too: the old query joined the flat only). Observation, unreachable;</li>
     * <li>deleted tenancy, tenant link without its own date: the screens' one-member read and the candidates read refuse
     * ({@code EntityNotFoundException}); the batched viewer-links read of the money audience gives the tenant link with NO start date
     * (would see every bill), exactly as the joined query before BUG-7 did: <b>SEC-10 (Low), current behaviour recorded, turn round when
     * fixed</b>.</li>
     * </ul>
     */
    @Test
    void sec10_aSoftDeletedFlatWingOrTenancyUnderACurrentLink_recorded() throws Exception {
        FlatApi api = new FlatApi(mvc);
        World a = world(api, "SX" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
        UUID sa = a.admin().society().getId();
        List<UUID> flats = List.of(a.flat());
        List<UUID> members = List.of(a.ownerM().getId(), a.tenantM().getId());

        owner.update("update flat_link set moved_in_on = null where member_id = ?", a.tenantM().getId());
        owner.update("update tenancy set deleted_at = now(), deleted_by = 'test' where id = ?", a.tenancy());
        Map<UUID, List<BillViewerLink>> batch = in(sa, () -> facts.billViewerLinks(members));
        assertThat(batch.get(a.tenantM().getId())).as("SEC-10 recorded: tenant link of a deleted tenancy, no start date")
                .containsExactly(new BillViewerLink(a.flat(), batch.get(a.ownerM().getId()).getFirst().label(), LinkRelation.TENANT, null));
        List<Object> oldJoin = in(sa, () -> em.createQuery("select t.movedInOn from FlatLink l join l.flat f join f.wing w left join l.tenancy t "
                + "where l.memberId = :m and l.movedOutOn is null").setParameter("m", a.tenantM().getId()).getResultList().stream().map(o -> (Object) o).toList());
        assertThat(oldJoin).as("the pre-BUG-7 joined query gave the same empty date").containsExactly((Object) null);
        assertThat(refused(() -> in(sa, () -> facts.billViewerLinks(a.tenantM().getId())))).as("screens: refused").isTrue();
        assertThat(refused(() -> in(sa, () -> recipients.currentLinks(flats, OWNER_TENANT)))).as("expansion candidates: refused").isTrue();
        owner.update("update tenancy set deleted_at = null, deleted_by = null where id = ?", a.tenancy());

        owner.update("update wing set deleted_at = now(), deleted_by = 'test' where id = (select wing_id from flat where id = ?)", a.flat());
        assertThat(in(sa, () -> facts.billViewerLinks(members))).isEmpty();
        assertThat(in(sa, () -> recipients.currentLinks(flats, OWNER_TENANT))).as("observation recorded").hasSize(2);
        assertThat(in(sa, () -> recipients.currentRelationsBetween(flats, members))).as("observation recorded").hasSize(2);

        owner.update("update flat set deleted_at = now(), deleted_by = 'test' where id = ?", a.flat());
        assertThat(in(sa, () -> facts.billViewerLinks(members))).isEmpty();
        assertThat(in(sa, () -> recipients.currentLinks(flats, OWNER_TENANT))).isEmpty();
        assertThat(in(sa, () -> recipients.currentRelationsBetween(flats, members))).as("SEC-7 read: a deleted flat holds no link").isEmpty();
    }

    private static boolean refused(Runnable call) {
        try {
            call.run();
            return false;
        } catch (jakarta.persistence.EntityNotFoundException | org.springframework.orm.jpa.JpaObjectRetrievalFailureException e) {
            return true;
        }
    }

    @Test
    void theReadOnlyLinkCopiesCannotBeWrittenThroughTheEntity() throws Exception {
        for (String name : List.of("flatId", "tenancyId")) {
            Column column = FlatLink.class.getDeclaredField(name).getAnnotation(Column.class);
            assertThat(column.insertable()).as(name).isFalse();
            assertThat(column.updatable()).as(name).isFalse();
        }
        assertThat(java.util.Arrays.stream(FlatLink.class.getMethods()).map(java.lang.reflect.Method::getName))
                .as("no setter for the copies").doesNotContain("setFlatId", "setTenancyId");

        FlatApi api = new FlatApi(mvc);
        World a = world(api, "SW" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
        UUID sa = a.admin().society().getId();
        String otherFlat = api.flat(a.admin(), owner.queryForObject("select wing_id::text from flat where id = ?", String.class, a.flat()), "2");
        UUID linkId = owner.queryForObject("select id from flat_link where member_id = ? and flat_id = ?", UUID.class, a.tenantM().getId(), a.flat());
        Field flatId = FlatLink.class.getDeclaredField("flatId");
        Field tenancyId = FlatLink.class.getDeclaredField("tenancyId");
        flatId.setAccessible(true);
        tenancyId.setAccessible(true);

        // update: the copies changed in memory, another column made dirty, flushed
        in(sa, () -> {
            FlatLink l = links.findById(linkId).orElseThrow();
            try {
                flatId.set(l, UUID.fromString(otherFlat));
                tenancyId.set(l, UUID.randomUUID());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            l.setPrimary(!l.isPrimary());
            em.flush();
            return null;
        });
        Map<String, Object> row = owner.queryForMap("select flat_id, tenancy_id from flat_link where id = ?", linkId);
        assertThat(row).containsEntry("flat_id", a.flat()).containsEntry("tenancy_id", a.tenancy());

        // insert: a new link whose copies point elsewhere is stored with the flat and tenancy of its associations
        Member fam = login.member(a.admin().society(), TestLogin.randomMobile(), "Fam Insert", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        UUID inserted = in(sa, () -> {
            FlatLink l = new FlatLink(flatRepo.getReferenceById(a.flat()), fam.getId(), null, LinkRelation.FAMILY, com.hsp.flat.entity.Household.OWNER,
                    com.hsp.flat.entity.FamilyRelation.SPOUSE, false, null, null);
            try {
                flatId.set(l, UUID.fromString(otherFlat));
                tenancyId.set(l, a.tenancy());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            FlatLink saved = links.save(l);
            em.flush();
            return saved.getId();
        });
        Map<String, Object> newRow = owner.queryForMap("select flat_id, tenancy_id from flat_link where id = ?", inserted);
        assertThat(newRow.get("flat_id")).isEqualTo(a.flat());
        assertThat(newRow.get("tenancy_id")).isNull();
        owner.update("delete from flat_link where id = ?", inserted);
    }
}
