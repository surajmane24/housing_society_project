package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.notice.service.NoticeReaders;
import com.hsp.notice.service.NoticeReaders.Reader;
import com.hsp.notice.service.NoticeVisibility;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-008 C-1, D-10: the rule for one person ({@code NoticeVisibility}, tried through the feed, the search, the details and {@code maySee}) and the
 * rule for many ({@code NoticeReaders}) give the same answer for every kind of person.
 */
class NoticeReadersIT extends NoticeApiSupport {

    @Autowired NoticeReaders readers;
    @Autowired NoticeVisibility visibility;
    @Autowired NoticeRepository notices;
    @Autowired TransactionTemplate tx;

    private record Kind(LoggedIn who, boolean reads, boolean manages) {}

    private Kind resident(LoggedIn of, Role role, String relation) {
        LoggedIn p = person(of, "Asha Rao", role);
        link(p, flat(of), relation, null);
        return new Kind(p, true, false);
    }

    private Map<String, Kind> people(LoggedIn a) {
        Map<String, Kind> m = new LinkedHashMap<>();
        m.put("Society Admin without a flat", new Kind(person(a, "Asha Rao", Role.SOCIETY_ADMIN), true, true));
        m.put("Treasurer without a flat", new Kind(person(a, "Asha Rao", Role.TREASURER), true, false));
        m.put("Committee member without a flat", new Kind(a, true, true));
        m.put("Owner", resident(a, Role.OWNER, "OWNER"));
        m.put("Tenant", resident(a, Role.TENANT, "TENANT"));
        m.put("Family member", resident(a, Role.FAMILY_MEMBER, "FAMILY"));
        LoggedIn since = person(a, "Asha Rao", Role.OWNER);
        link(since, flat(a), "OWNER", today().minusYears(2));
        m.put("Owner since a date", new Kind(since, true, false));
        LoggedIn future = person(a, "Asha Rao", Role.TENANT);
        link(future, flat(a), "TENANT", today().plusDays(10));
        m.put("Tenant who moves in later", new Kind(future, true, false)); // a link without an end is current, as everywhere in HSP
        LoggedIn several = person(a, "Asha Rao", Role.OWNER);
        UUID sold = flat(a);
        link(several, sold, "OWNER", null);
        link(several, flat(a), "OWNER", null);
        link(several, flat(a), "FAMILY", null);
        moveOut(several, sold);
        m.put("Owner of several flats, one sold", new Kind(several, true, false));
        LoggedIn left = person(a, "Asha Rao", Role.TENANT);
        UUID old = flat(a);
        link(left, old, "TENANT", today().minusDays(30));
        moveOut(left, old);
        m.put("Moved out", new Kind(left, false, false));
        LoggedIn treasurerLeft = person(a, "Asha Rao", Role.TREASURER, Role.OWNER);
        UUID theirs = flat(a);
        link(treasurerLeft, theirs, "OWNER", null);
        moveOut(treasurerLeft, theirs);
        m.put("Treasurer who sold the flat", new Kind(treasurerLeft, true, false));
        m.put("Not linked yet", new Kind(person(a, "Asha Rao", Role.OWNER), false, false));
        LoggedIn gone = resident(a, Role.OWNER, "OWNER").who();
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        m.put("Deactivated", new Kind(gone, false, false));
        LoggedIn b = manager();
        m.put("Manager of another society", new Kind(b, false, false));
        m.put("Owner in another society", new Kind(resident(b, Role.OWNER, "OWNER").who(), false, false));
        return m;
    }

    @Test
    void bothRulesAgree() throws Exception {
        LoggedIn a = manager();
        Map<String, Kind> people = people(a);
        String live = published(a, "title", "Live one");
        String draft = draft(a);
        UUID society = a.society().getId();
        Set<UUID> all = SocietyContext.runAs(society, () -> readers.all()).stream().map(Reader::memberId).collect(Collectors.toSet());
        List<Reader> among = SocietyContext.runAs(society, () -> readers.among(people.values().stream().map(k -> k.who().member().getId()).toList()));
        Set<UUID> amongIds = among.stream().map(Reader::memberId).collect(Collectors.toSet());
        for (var e : people.entrySet()) {
            String kind = e.getKey();
            Kind k = e.getValue();
            UUID member = k.who().member().getId();
            assertThat(all.contains(member)).as("%s, all", kind).isEqualTo(k.reads());
            assertThat(amongIds.contains(member)).as("%s, among", kind).isEqualTo(k.reads());
            assertThat(maySee(society, member, live)).as("%s, maySee", kind).isEqualTo(k.reads());
            assertThat(maySee(society, member, draft)).as("%s, maySee a draft", kind).isEqualTo(k.manages());
            int details = open(k.who(), live).andReturn().getResponse().getStatus();
            assertThat(details == 200).as("%s, details %d", kind, details).isEqualTo(k.reads());
            assertThat(open(k.who(), draft).andReturn().getResponse().getStatus() == 200).as("%s, details of a draft", kind).isEqualTo(k.manages());
            for (String[] query : new String[][] {{}, {"q", "live one"}}) {
                var feed = fetch(k.who(), API, query);
                boolean sees = feed.andReturn().getResponse().getStatus() == 200 && !NoticeApiSupport.<List<String>>read(feed, "$.items[*].id").isEmpty();
                assertThat(sees).as("%s, feed %s", kind, List.of(query)).isEqualTo(k.reads());
            }
        }
        assertThat(all).as("nobody else").hasSize((int) people.values().stream().filter(Kind::reads).count());
        assertThat(SocietyContext.runAs(society, () -> readers.count())).isEqualTo(all.size());
        assertThat(among).filteredOn(r -> r.memberId().equals(people.get("Owner of several flats, one sold").who().member().getId())).singleElement()
                .satisfies(r -> assertThat(r.flats()).hasSize(2));
        assertThat(among).filteredOn(r -> r.memberId().equals(a.member().getId())).singleElement().satisfies(r -> assertThat(r.flats()).isEmpty());
    }

    private boolean maySee(UUID society, UUID member, String notice) {
        return SocietyContext.runAs(society, () -> tx.execute(s -> {
            Notice n = notices.findById(UUID.fromString(notice)).orElseThrow();
            return visibility.maySee(member, n);
        }));
    }
}
