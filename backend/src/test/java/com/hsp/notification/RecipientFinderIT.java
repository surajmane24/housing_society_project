package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.service.NotificationCatalogue;
import com.hsp.notification.service.RecipientFinder;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** US-1 AC-1.5, BR-4, E-1 to E-3, design 5.2 steps 4.1 to 4.3: who the Recipients are at processing time. */
class RecipientFinderIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired RecipientFinder finder;
    @Autowired NotificationCatalogue catalogue;
    @Autowired TransactionTemplate tx;

    private List<UUID> find(NotificationWorld w, String type, RecipientRule rule) {
        return recipients(w, type, rule).stream().map(Recipient::memberId).toList();
    }

    private List<Recipient> recipients(NotificationWorld w, String type, RecipientRule rule) {
        return SocietyContext.runAs(w.society, () -> tx.execute(s -> finder.find(catalogue.type(type), rule, null, null, Map.of())));
    }

    /** AC-1.5: Deactivated and Invited persons are left out, a member of another society too, each person once. */
    @Test
    void personsOnlyActiveOfThisSocietyOnce() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        NotificationWorld other = new NotificationWorld(login, mvc);
        Member active = w.person("Asha Active", Role.OWNER);
        Member deactivated = w.person("Dev Deactivated", Role.OWNER);
        w.setStatus(deactivated, MemberStatus.DEACTIVATED);
        Member invited = w.invited("Ira Invited", Role.OWNER);
        Member stranger = other.person("Sam Stranger", Role.OWNER);
        assertThat(find(w, NotificationTestTypes.NOTICE, RecipientRule.persons(active.getId(), deactivated.getId(), invited.getId(),
                stranger.getId(), active.getId()))).containsExactly(active.getId());
    }

    /** AC-1.5: current Owner and Tenant links match; a Family link does not when not asked; an ended link never (E-1: flat sold). */
    @Test
    void flatResidentsByCurrentLinksOnly() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("101");
        Member owner = w.person("Olga Owner", Role.OWNER);
        Member tenant = w.person("Tara Tenant", Role.TENANT);
        Member family = w.person("Farah Family", Role.FAMILY_MEMBER);
        Member sold = w.person("Sunil Sold", Role.OWNER);
        w.owner(flat, owner);
        w.owner(flat, sold);
        w.tenant(flat, tenant, "2026-01-15");
        w.family(flat, family);
        w.endLinks(flat, sold);
        assertThat(find(w, NotificationTestTypes.NOTICE, RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT)))
                .containsExactlyInAnyOrder(owner.getId(), tenant.getId());
        assertThat(find(w, NotificationTestTypes.NOTICE, RecipientRule.flatResidents(flat, LinkRelation.FAMILY))).containsExactly(family.getId());
    }

    /** E-2: an Admin who is also Treasurer, asked by both roles, gets one Notification; a deactivated Treasurer none. */
    @Test
    void societyRolesEachPersonOnce() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member both = w.person("Bina Both", Role.SOCIETY_ADMIN, Role.TREASURER);
        Member gone = w.person("Gopal Gone", Role.TREASURER);
        w.setStatus(gone, MemberStatus.DEACTIVATED);
        Member committee = w.person("Chetan Committee", Role.COMMITTEE_MEMBER);
        List<UUID> found = find(w, NotificationTestTypes.NOTICE, RecipientRule.societyRoles(Role.SOCIETY_ADMIN, Role.TREASURER));
        assertThat(found).contains(both.getId(), w.admin.member().getId()).doesNotContain(gone.getId(), committee.getId());
        assertThat(found).doesNotHaveDuplicates();
    }

    /** E-3 and design 5.2 step 2: owner of one flat and tenant of another; with tenants Off he gets the owner flat's only. */
    @Test
    void ownerOfOneFlatTenantOfAnotherFollowsTheTenantSwitch() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID owned = w.flat("201");
        UUID rented = w.flat("202");
        Member both = w.person("Ravi Both", Role.OWNER);
        Member landlord = w.person("Lata Landlord", Role.OWNER);
        w.owner(owned, both);
        w.owner(rented, landlord);
        w.tenant(rented, both, "2026-02-01");
        RecipientRule ownedFlat = RecipientRule.flatResidents(owned, LinkRelation.OWNER, LinkRelation.TENANT);
        RecipientRule rentedFlat = RecipientRule.flatResidents(rented, LinkRelation.OWNER, LinkRelation.TENANT);
        assertThat(find(w, NotificationTestTypes.TENANT_SWITCH, rentedFlat)).containsExactlyInAnyOrder(landlord.getId(), both.getId());
        w.settings(false, true);
        assertThat(find(w, NotificationTestTypes.TENANT_SWITCH, rentedFlat)).containsExactly(landlord.getId());
        assertThat(find(w, NotificationTestTypes.TENANT_SWITCH, ownedFlat)).containsExactly(both.getId());
        // a type that does not name the switch is not affected
        assertThat(find(w, NotificationTestTypes.NOTICE, rentedFlat)).containsExactlyInAnyOrder(landlord.getId(), both.getId());
    }

    /** D-8: the audience of the type sees only Active, unique candidates, may drop some and gives each his own Values. */
    @Test
    void theAudienceRefinesAndGivesOwnValues() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member kept = w.person("Kiran Kept", Role.OWNER);
        Member dropped = w.person("Dropped Person", Role.OWNER);
        List<Recipient> found = recipients(w, NotificationTestTypes.AUDIENCE, RecipientRule.persons(kept.getId(), dropped.getId()));
        assertThat(found).extracting(Recipient::memberId).containsExactly(kept.getId());
        assertThat(found.get(0).values()).containsEntry("amount", com.hsp.notification.api.Value.money(new BigDecimal("10.00")));
        assertThat(found.get(0).language()).isEqualTo("en");
        assertThat(found.get(0).toString()).doesNotContain("Kiran");
    }
}
