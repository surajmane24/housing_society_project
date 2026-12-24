package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.api.Channel;
import com.hsp.notification.delivery.RecordingPushSender;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** F-008 US-12, AC-4.1, 4.4, 6.6, 9.4: who gets the one message about a notice, when, what it says, and what stops it. */
@PushTest
class NoticeNotificationIT extends NoticeApiSupport {

    private static final String INBOX = "/api/v1/me/inbox-items";
    private static final String REASON = "Wrong date";

    @Autowired NotificationTestSupport nts;
    @Autowired RecordingPushSender phones;

    @BeforeEach
    void noon() {
        phones.reset();
        at(LocalTime.NOON);
    }

    @AfterEach
    void noPushes() {
        phones.reset();
    }

    private void at(LocalTime time) {
        PushTest.Clock.at(clock, time);
    }

    private void phone(LoggedIn who) throws Exception {
        send(login.login(who.member(), "MOBILE"), put("/api/v1/me/devices/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
    }

    private LoggedIn ownerWithPhone(LoggedIn of, String name) throws Exception {
        LoggedIn o = owner(of, name);
        phone(o);
        return o;
    }

    private void pushOff(LoggedIn who) throws Exception {
        send(who, put("/api/v1/me/notification-settings").contentType(MediaType.APPLICATION_JSON).content("{\"preferences\":[{\"category\":\"NOTICES\",\"channel\":\"PUSH\",\"enabled\":false}]}"))
                .andExpect(status().isOk());
    }

    private int process(LoggedIn of) {
        return nts.process(of.society().getId());
    }

    private List<Map<String, Object>> inbox(LoggedIn who) {
        return nts.inboxOf(who.member().getId());
    }

    private Map<String, Object> push(LoggedIn who) {
        return nts.delivery(who.member().getId(), Channel.PUSH);
    }

    private int pushes(LoggedIn who) {
        return phones.sentTo(who.member().getId()).size();
    }

    private List<Map<String, Object>> requests(LoggedIn of) {
        return db.queryForList("select type, request_key, priority, source_kind, source_id::text as source, flat_id, requested_by_member_id from notification_request where society_id = ?"
                + " order by created_at, id", of.society().getId());
    }

    /** "Open" as the person sees it in the inbox. */
    private boolean canOpen(LoggedIn who) throws Exception {
        LoggedIn now = again(who);
        return read(fetch(now, INBOX + "/" + inbox(who).getFirst().get("id")).andExpect(status().isOk()), "$.source.available");
    }

    /** AC-12.1, 12.6, 12.7, trap 13: every reader but the publisher, once, however many flats; nobody else; no e-mail. */
    @Test
    void everyReaderButThePublisher() throws Exception {
        LoggedIn a = manager();
        Map<String, LoggedIn> readers = new LinkedHashMap<>();
        readers.put("Society Admin", person(a, "Asha Rao", Role.SOCIETY_ADMIN));
        readers.put("Treasurer", person(a, "Asha Rao", Role.TREASURER));
        readers.put("Another Committee member", person(a, "Asha Rao", Role.COMMITTEE_MEMBER));
        readers.put("Owner", owner(a, "Asha Rao"));
        LoggedIn tenant = person(a, "Asha Rao", Role.TENANT);
        link(tenant, flat(a), "TENANT", null);
        readers.put("Tenant", tenant);
        LoggedIn family = person(a, "Asha Rao", Role.FAMILY_MEMBER);
        link(family, flat(a), "FAMILY", null);
        readers.put("Family member", family);
        LoggedIn several = person(a, "Asha Rao", Role.OWNER, Role.TENANT, Role.COMMITTEE_MEMBER);
        link(several, flat(a), "OWNER", null);
        link(several, flat(a), "OWNER", null);
        link(several, flat(a), "TENANT", null);
        readers.put("Three flats and a committee role", several);
        Map<String, LoggedIn> others = new LinkedHashMap<>();
        others.put("Publisher", a);
        others.put("Not linked", person(a, "Asha Rao", Role.OWNER));
        LoggedIn left = person(a, "Asha Rao", Role.TENANT);
        UUID old = flat(a);
        link(left, old, "TENANT", today().minusDays(30));
        moveOut(left, old);
        others.put("Moved out", left);
        LoggedIn gone = owner(a, "Asha Rao");
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        others.put("Deactivated", gone);
        LoggedIn b = manager();
        others.put("Manager of another society", b);
        others.put("Owner in another society", owner(b, "Asha Rao"));

        int said = read(fetch(a, API + "/audience").andExpect(status().isOk()), "$.recipients");
        String id = published(a, "title", "Lift closed", "text", "The text stays inside HSP");
        assertThat(requests(a)).singleElement().satisfies(r -> assertThat(r).containsEntry("type", "NOTICE_PUBLISHED").containsEntry("request_key", "notice:" + id).containsEntry("priority", "NORMAL")
                .containsEntry("source_kind", "NOTICE").containsEntry("source", id).containsEntry("flat_id", null).containsEntry("requested_by_member_id", a.member().getId()));
        process(a);
        process(a);
        process(b);
        readers.forEach((kind, who) -> {
            assertThat(inbox(who)).as(kind).singleElement().satisfies(i -> assertThat(i).containsEntry("type", "NOTICE_PUBLISHED").containsEntry("title", "New notice: Lift closed")
                    .containsEntry("body", "The committee has published a new notice. Open it to read it."));
            assertThat(nts.deliveriesOf(who.member().getId())).as("%s, no e-mail", kind).extracting(d -> d.get("channel")).containsExactly("PUSH");
        });
        others.forEach((kind, who) -> {
            assertThat(inbox(who)).as(kind).isEmpty();
            assertThat(nts.deliveriesOf(who.member().getId())).as(kind).isEmpty();
        });
        assertThat(said).as("the number of the confirmation (R-7)").isEqualTo(readers.size());
        assertThat(db.queryForObject("select count(*) from notification_request where society_id = ? and placeholder_values::text like '%stays inside%'", Integer.class, a.society().getId())).isZero();
    }

    /** AC-12.2: the same moment, one with the mark and one without; F-010 decides everything else. */
    @Test
    void atNightUrgentGoesAndNormalWaits() throws Exception {
        at(LocalTime.of(23, 30));
        LoggedIn a = manager();
        LoggedIn on = ownerWithPhone(a, "Switch On");
        LoggedIn off = ownerWithPhone(a, "Switch Off");
        pushOff(off);
        published(a, "title", "Meeting");
        process(a);
        assertThat(push(on)).containsEntry("status", "HELD");
        assertThat(((Timestamp) push(on).get("next_attempt_at")).toInstant().atZone(ZoneId.of("Asia/Kolkata")).toLocalDateTime()).isEqualTo(today().plusDays(1).atTime(7, 0));
        assertThat(push(off)).containsEntry("status", "SKIPPED").containsEntry("reason", "OFF_BY_YOU");
        assertThat(inbox(off)).hasSize(1);
        assertThat(phones.sent()).isEmpty();

        published(a, "title", "Gas leak", "urgent", true);
        assertThat(requests(a).get(1)).containsEntry("type", "NOTICE_URGENT").containsEntry("priority", "URGENT");
        process(a);
        for (LoggedIn who : List.of(on, off)) {
            assertThat(phones.sentTo(who.member().getId())).singleElement().satisfies(p -> {
                assertThat(p.title()).isEqualTo("Urgent notice");
                assertThat(p.body()).isEqualTo("Gas leak");
            });
            assertThat(inbox(who)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("New notice: Meeting", "Urgent notice: Gas leak");
        }
        clock.advance(Duration.ofHours(7).plusMinutes(31));
        process(a);
        assertThat(phones.sentTo(on.member().getId())).hasSize(2).last().satisfies(p -> {
            assertThat(p.title()).isEqualTo("New notice");
            assertThat(p.body()).isEqualTo("Meeting");
        });
        assertThat(pushes(off)).isEqualTo(1);
    }

    /** AC-12.5, 4.4: whatever happens to a notice, there is one request for it. */
    @Test
    void onlyOnceForEver() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form("publish", true, "pinned", true)).andExpect(status().isCreated()), "$.id");
        create(a, key, form("publish", true, "pinned", true)).andExpect(status().isOk());
        process(a);
        refused(publish(a, id, 0, true), 409, "NOTICE_ALREADY_PUBLISHED");
        change(a, id, 0, "title", "Another title", "showUntil", today().toString()).andExpect(status().isOk());
        unpin(a, id, 1).andExpect(status().isOk());
        pin(a, id, 2).andExpect(status().isOk());
        clock.advance(Duration.ofDays(1));
        LoggedIn next = again(a);
        change(next, id, 3, "title", "Another title", "showUntil", today().plusDays(3).toString()).andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("PUBLISHED"));
        process(a);
        withdraw(next, id, 4, REASON).andExpect(status().isOk());
        process(a);
        assertThat(requests(a)).hasSize(1);
        assertThat(inbox(o)).singleElement().satisfies(i -> assertThat(i).containsEntry("title", "New notice: Water supply off"));

        String draft = draft(next);
        List<Integer> answers = both(() -> publish(next, draft, 0, false).andReturn().getResponse().getStatus(), () -> publish(next, draft, 0, true).andReturn().getResponse().getStatus());
        assertThat(answers).containsExactlyInAnyOrder(200, 409);
        process(a);
        assertThat(requests(a)).hasSize(2);
        assertThat(inbox(o)).hasSize(2);
    }

    /** No draft and no refused publish asks for a message: it is part of the same transaction. */
    @Test
    void nothingWithoutAPublish() throws Exception {
        LoggedIn a = manager();
        String id = draft(a);
        change(a, id, 0, "title", "Changed draft").andExpect(status().isOk());
        for (int i = 0; i < 3; i++) {
            published(a, "urgent", true);
        }
        refused(publish(a, id, 1, true), 409, "NOTICE_URGENT_LIMIT");
        refused(create(a, form("publish", true, "urgent", true)), 409, "NOTICE_URGENT_LIMIT");
        remove(a, id, 1).andExpect(status().isNoContent());
        assertThat(requests(a)).hasSize(3);
    }

    /** AC-12.6, and the people who move between the publish and the message: the rule looks at the moment it is made. */
    @Test
    void peopleWhoComeAndGo() throws Exception {
        LoggedIn a = manager();
        LoggedIn leaves = person(a, "Leaves First", Role.OWNER);
        UUID sold = flat(a);
        link(leaves, sold, "OWNER", null);
        LoggedIn moves = person(a, "Keeps One", Role.OWNER);
        UUID one = flat(a);
        link(moves, one, "OWNER", null);
        link(moves, flat(a), "OWNER", null);
        LoggedIn role = person(a, "Loses Role", Role.COMMITTEE_MEMBER, Role.OWNER);
        published(a);
        moveOut(leaves, sold);
        moveOut(moves, one);
        db.update("update society_member set roles = array_remove(roles, 'COMMITTEE_MEMBER') where id = ?", role.member().getId());
        process(a);
        assertThat(inbox(leaves)).as("moved out before the message was made").isEmpty();
        assertThat(inbox(role)).as("lost the committee role, no flat").isEmpty();
        assertThat(inbox(moves)).as("still has a flat").hasSize(1);
        LoggedIn joiner = owner(a, "Came Later");
        process(a);
        assertThat(inbox(joiner)).isEmpty();
        fetch(joiner, API).andExpect(jsonPath("$.items[0].isNew").value(true));
    }

    /** A person whose last link is ended by the committee while the push is held gets no push any more. */
    @Test
    void whoMovesOutWhileThePushIsHeldGetsNone() throws Exception {
        at(LocalTime.of(23, 0));
        LoggedIn a = person(manager(), "Admin", Role.SOCIETY_ADMIN);
        LoggedIn leaves = person(a, "Leaves Now", Role.FAMILY_MEMBER);
        UUID flat = flat(a);
        link(leaves, flat, "FAMILY", null);
        phone(leaves);
        LoggedIn stays = ownerWithPhone(a, "Stays Here");
        published(a);
        process(a);
        assertThat(push(leaves)).containsEntry("status", "HELD");
        Map<String, Object> link = db.queryForMap("select id, version from flat_link where member_id = ?", leaves.member().getId());
        postTo(a, "/api/v1/flats/" + flat + "/links/" + link.get("id") + "/end", Map.of("date", today().toString(), "version", link.get("version"))).andExpect(status().isOk());
        clock.advance(Duration.ofHours(9));
        process(a);
        assertThat(push(leaves)).containsEntry("status", "SKIPPED").containsEntry("reason", "PERSON_NOT_ACTIVE");
        assertThat(pushes(leaves)).isZero();
        assertThat(pushes(stays)).isEqualTo(1);
    }

    /** AC-12.8: withdrawn or past its last day while the push is held or queued. Another notice of the same night goes. */
    @Test
    void aWaitingPushOfANoticeThatIsOverIsNotSent() throws Exception {
        at(LocalTime.of(23, 0));
        LoggedIn a = manager();
        LoggedIn first = ownerWithPhone(a, "First Reader");
        String withdrawn = published(a, "title", "Withdrawn one");
        published(a, "title", "Last day today", "showUntil", today().toString());
        published(a, "title", "Still live");
        process(a);
        assertThat(nts.deliveriesOf(first.member().getId())).extracting(d -> d.get("status")).containsOnly("HELD").hasSize(3);
        withdraw(a, withdrawn, 0, REASON).andExpect(status().isOk());
        clock.advance(Duration.ofHours(9));
        process(a);
        assertThat(nts.deliveriesOf(first.member().getId())).extracting(d -> d.get("body") + " " + d.get("status") + " " + d.get("reason"))
                .containsExactlyInAnyOrder("Withdrawn one SKIPPED SOURCE_CLOSED", "Last day today SKIPPED SOURCE_CLOSED", "Still live SENT null");
        assertThat(phones.sentTo(first.member().getId())).singleElement().satisfies(p -> assertThat(p.body()).isEqualTo("Still live"));
        assertThat(inbox(first)).as("the Inbox items stay (E-5)").hasSize(3);

        LoggedIn day = again(a);
        String queued = published(day, "title", "Queued one");
        nts.expandOnly(a.society().getId());
        withdraw(day, queued, 0, REASON).andExpect(status().isOk());
        process(a);
        assertThat(phones.sentTo(first.member().getId())).hasSize(1);
    }

    /** Withdrawn before the message was made: nobody gets one. */
    @Test
    void withdrawnBeforeTheMessageWasMade() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = ownerWithPhone(a, "Asha Rao");
        String id = published(a);
        withdraw(a, id, 0, REASON).andExpect(status().isOk());
        process(a);
        assertThat(inbox(o)).isEmpty();
        assertThat(nts.deliveriesOf(o.member().getId())).isEmpty();
        assertThat(nts.request(a.society().getId(), "NOTICE_PUBLISHED", "notice:" + id)).containsEntry("status", "DONE").containsEntry("recipient_count", 0);
    }

    /** AC-6.6, 12.4: "Open" follows the rule of the notice, at every look. */
    @Test
    void openFromTheInbox() throws Exception {
        LoggedIn a = manager();
        LoggedIn admin = person(a, "Second Manager", Role.SOCIETY_ADMIN);
        LoggedIn treasurer = person(a, "Tara Rao", Role.TREASURER);
        LoggedIn o = person(a, "Asha Rao", Role.OWNER);
        UUID flat = flat(a);
        link(o, flat, "OWNER", null);
        String id = published(a, "showUntil", today().toString());
        process(a);
        fetch(o, INBOX + "/" + inbox(o).getFirst().get("id")).andExpect(jsonPath("$.source.kind").value("NOTICE")).andExpect(jsonPath("$.source.id").value(id))
                .andExpect(jsonPath("$.source.available").value(true));
        clock.advance(Duration.ofDays(1));
        assertThat(canOpen(o)).as("expired").isFalse();
        assertThat(canOpen(treasurer)).as("expired, Treasurer").isFalse();
        assertThat(canOpen(admin)).as("expired, manager").isTrue();
        LoggedIn next = again(a);
        change(next, id, 0, "showUntil", null).andExpect(status().isOk());
        assertThat(canOpen(o)).as("live again").isTrue();
        moveOut(o, flat);
        assertThat(canOpen(o)).as("no link any more").isFalse();
        assertThat(canOpen(treasurer)).isTrue();
        withdraw(next, id, 1, REASON).andExpect(status().isOk());
        assertThat(canOpen(treasurer)).as("withdrawn").isFalse();
        assertThat(canOpen(admin)).as("withdrawn, manager").isTrue();
    }

    /** AC-9.4: opening the notice in the feed reads the Inbox item too, for that person only; the held push is not sent. */
    @Test
    void openingTheNoticeReadsTheInboxItem() throws Exception {
        at(LocalTime.of(23, 0));
        LoggedIn a = manager();
        LoggedIn reads = ownerWithPhone(a, "Reads Now");
        LoggedIn sleeps = ownerWithPhone(a, "Sleeps Now");
        String id = published(a, "title", "First");
        published(a, "title", "Second");
        process(a);
        open(reads, id).andExpect(status().isOk());
        assertThat(inbox(reads)).filteredOn(i -> i.get("read_at") != null).singleElement().satisfies(i -> assertThat(i).containsEntry("title", "New notice: First"));
        assertThat(inbox(sleeps)).allSatisfy(i -> assertThat(i).containsEntry("read_at", null));
        Object at = inbox(reads).stream().filter(i -> i.get("read_at") != null).findFirst().orElseThrow().get("read_at");
        clock.advance(Duration.ofMinutes(1));
        open(reads, id).andExpect(status().isOk());
        assertThat(inbox(reads)).extracting(i -> i.get("read_at")).contains(at);
        clock.advance(Duration.ofHours(9));
        process(a);
        assertThat(phones.sentTo(reads.member().getId())).singleElement().satisfies(p -> assertThat(p.body()).isEqualTo("Second"));
        assertThat(pushes(sleeps)).isEqualTo(2);
    }

    /** AC-12.9: the frame in the person's language, the title as the committee wrote it: no Placeholder, no HTML, no translation. */
    @Test
    void languagesAndTheTitleAsItIs() throws Exception {
        LoggedIn a = manager();
        LoggedIn hi = ownerWithPhone(a, "Hindi Reader");
        LoggedIn mr = ownerWithPhone(a, "Marathi Reader");
        LoggedIn en = ownerWithPhone(a, "English Reader");
        for (var e : Map.of(hi, "hi", mr, "mr").entrySet()) {
            db.update("update person set language = ? where id = (select person_id from society_member where id = ?)", e.getValue(), e.getKey().member().getId());
        }
        String title = "\u092a\u093e\u0923\u0940 <b>{title}</b> 100%";
        published(a, "title", title);
        published(a, "title", title, "urgent", true);
        process(a);
        assertThat(inbox(hi)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("नया नोटिस: " + title, "अत्यावश्यक नोटिस: " + title);
        assertThat(inbox(mr)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("नवीन नोटीस: " + title, "तातडीची नोटीस: " + title);
        assertThat(inbox(en)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("New notice: " + title, "Urgent notice: " + title);
        for (LoggedIn who : List.of(hi, mr, en)) {
            assertThat(phones.sentTo(who.member().getId())).hasSize(2).allSatisfy(p -> assertThat(p.body()).isEqualTo(title));
        }
    }

    /** AC-12.3: the switch for everybody, On at the start; both types in the log of the Society Admin, none of it for the Treasurer. */
    @Test
    void settingsAndLog() throws Exception {
        LoggedIn a = manager();
        for (Role role : Role.values()) {
            fetch(person(a, "Asha Rao", role), "/api/v1/me/notification-settings").andExpect(status().isOk())
                    .andExpect(jsonPath("$.categories[?(@.category=='NOTICES')].push.enabled").value(true)).andExpect(jsonPath("$.categories[?(@.category=='NOTICES')].push.locked").value(false));
        }
        published(a);
        published(a, "urgent", true);
        process(a);
        LoggedIn admin = person(a, "Asha Rao", Role.SOCIETY_ADMIN);
        List<String> types = read(fetch(admin, "/api/v1/notifications", "category", "NOTICES", "size", "100").andExpect(status().isOk()), "$.items[*].type");
        assertThat(types).contains("NOTICE_PUBLISHED", "NOTICE_URGENT");
        fetch(admin, "/api/v1/notifications", "type", "NOTICE_URGENT").andExpect(status().isOk()).andExpect(jsonPath("$.items[0].type").value("NOTICE_URGENT"));
        LoggedIn treasurer = person(a, "Asha Rao", Role.TREASURER);
        fetch(treasurer, "/api/v1/notifications").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        assertThat(fetch(treasurer, "/api/v1/notifications", "category", "NOTICES").andReturn().getResponse().getContentAsString()).doesNotContain("NOTICE_PUBLISHED");
        fetch(a, "/api/v1/notifications").andExpect(status().isForbidden());
    }
}
