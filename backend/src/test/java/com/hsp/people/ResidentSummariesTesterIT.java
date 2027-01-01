package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.society.entity.Society;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * {@link ResidentAccessService#summaries}, asked directly (F-012.1 design 15.7): bills, payments, expenses, flats, notices and statements take names and numbers from it, and
 * T-18 changed its query.
 */
class ResidentSummariesTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired ResidentAccessService people;
    final JdbcTemplate owner = OwnerJdbc.template();

    private Map<UUID, MemberSummary> ask(Society society, List<UUID> ids, boolean mayViewMobile) {
        return SocietyContext.runAs(society.getId(), () -> people.summaries(ids, mayViewMobile));
    }

    @Test
    void onlyLivePeopleOfTheOwnSocietyAndTheWholeNumberOnlyWithTheRight() {
        Society here = login.society();
        Society there = login.society();
        MobileNumber mobile = TestLogin.randomMobile();
        Member asha = login.member(here, mobile, "Asha Patil", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member left = login.member(here, TestLogin.randomMobile(), "Left Long Ago", Set.of(Role.TENANT), MemberStatus.DEACTIVATED);
        Member deleted = login.member(here, TestLogin.randomMobile(), "Deleted Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member stranger = login.member(there, TestLogin.randomMobile(), "Other Society", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update society_member set deleted_at = now() where id = ?", deleted.getId());
        List<UUID> ids = List.of(asha.getId(), left.getId(), deleted.getId(), stranger.getId(), UUID.randomUUID(), asha.getId());

        Map<UUID, MemberSummary> masked = ask(here, ids, false);
        assertThat(masked.keySet()).containsExactlyInAnyOrder(asha.getId(), left.getId());
        assertThat(masked.values()).allMatch(s -> s.mobile() == null);
        String digits = mobile.e164().substring(3);
        assertThat(masked.get(asha.getId()).name()).isEqualTo("Asha Patil");
        assertThat(masked.get(asha.getId()).maskedMobile()).isNotBlank().doesNotContain(digits).endsWith(mobile.lastFour());
        assertThat(masked.get(left.getId()).status()).isEqualTo("DEACTIVATED");
        assertThat(masked.toString()).doesNotContain(digits);

        Map<UUID, MemberSummary> whole = ask(here, ids, true);
        assertThat(whole.keySet()).isEqualTo(masked.keySet());
        assertThat(whole.get(asha.getId()).mobile()).contains(digits);
        assertThat(whole.get(asha.getId()).maskedMobile()).isEqualTo(masked.get(asha.getId()).maskedMobile());

        assertThat(ask(there, ids, true).keySet()).containsExactly(stranger.getId());
        assertThat(ask(here, List.of(), true)).isEmpty();
    }

    /** One more than one question may hold (1,000). */
    @Test
    void oneThousandAndOnePeopleGiveAsManyAnswers() {
        Society here = login.society();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            ids.add(login.member(here, TestLogin.randomMobile(), "Person " + i, Set.of(Role.OWNER), MemberStatus.ACTIVE).getId());
        }
        Map<UUID, MemberSummary> all = ask(here, ids, false);
        assertThat(all.keySet()).containsExactlyInAnyOrderElementsOf(ids);
        for (int i = 0; i < ids.size(); i++) {
            assertThat(all.get(ids.get(i)).name()).isEqualTo("Person " + i);
        }
    }
}
