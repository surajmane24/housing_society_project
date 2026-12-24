package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notice.service.NoticeLock;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.delivery.RecordingPushSender;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-008, tester: what the tests of the developer leave open. A move-out through the real endpoint, files under two actions at the same moment, a reading
 * while the text changes, the push limit of F-010, and requests that no form sends.
 */
@PushTest
class NoticeTesterIT extends NoticeApiSupport {

    @Autowired NotificationTestSupport nts;
    @Autowired RecordingPushSender phones;
    @Autowired NoticeLock lock;
    @Autowired TransactionTemplate tx;

    private static Callable<Integer> code(Callable<ResultActions> call) {
        return () -> call.call().andReturn().getResponse().getStatus();
    }

    private List<String> files(LoggedIn who, String id) throws Exception {
        return read(open(who, id).andExpect(status().isOk()), "$.files[*].id");
    }

    /** "End link" as the committee does it on the flat page. */
    private void endLink(LoggedIn admin, UUID flat, LoggedIn who) throws Exception {
        Map<String, Object> link = db.queryForMap("select id, version from flat_link where member_id = ? and flat_id = ? and moved_out_on is null", who.member().getId(), flat);
        postTo(admin, "/api/v1/flats/" + flat + "/links/" + link.get("id") + "/end", Map.of("date", today().toString(), "version", link.get("version"))).andExpect(status().isOk());
    }

    /** AC-10.3, 10.9, 11.5: the committee ends the links; the same login, the kept addresses, the receipts and the Inbox item. */
    @Test
    void whoIsMovedOutByTheCommitteeLosesEveryDoorWithTheNextRequest() throws Exception {
        LoggedIn admin = person(manager(), "Admin Person", Role.SOCIETY_ADMIN);
        LoggedIn family = person(admin, "Leaves Both", Role.FAMILY_MEMBER);
        UUID first = flat(admin);
        UUID second = flat(admin);
        link(family, first, "FAMILY", null);
        link(family, second, "FAMILY", null);
        LoggedIn treasurer = person(admin, "Treasurer Leaves", Role.TREASURER, Role.FAMILY_MEMBER);
        link(treasurer, first, "FAMILY", null);
        String file = pdf(admin);
        String id = published(admin, "fileIds", List.of(file));
        nts.process(admin.society().getId());
        String item = nts.inboxOf(family.member().getId()).getFirst().get("id").toString();
        for (LoggedIn who : List.of(family, treasurer)) {
            open(who, id).andExpect(status().isOk());
        }
        fetch(admin, API + "/" + id + "/reads/summary").andExpect(jsonPath("$.read").value(2)).andExpect(jsonPath("$.flats").value(2)).andExpect(jsonPath("$.flatsRead").value(2));

        endLink(admin, first, family);
        endLink(admin, first, treasurer);
        for (LoggedIn who : List.of(family, treasurer)) { // another flat, a committee role
            download(who, id, file).andExpect(status().isOk());
            assertThat(titles(who, API)).hasSize(1);
        }
        fetch(admin, API + "/" + id + "/reads/summary").andExpect(jsonPath("$.read").value(2)).andExpect(jsonPath("$.flats").value(1)).andExpect(jsonPath("$.flatsRead").value(1));

        endLink(admin, second, family);
        for (String path : List.of(API, API + "?q=water", API + "/" + id, API + "/" + id + "/files/" + file, "/api/v1/me/inbox-items/" + item)) {
            var answer = fetch(family, path).andReturn().getResponse();
            assertThat(answer.getStatus()).as(path).isIn(401, 403);
            assertThat(answer.getContentAsString()).as(path).doesNotContain("Water supply", "Sunday");
        }
        fetch(admin, API + "/" + id + "/reads/summary").andExpect(jsonPath("$.read").value(1)).andExpect(jsonPath("$.flats").value(0));
        assertThat(receipts(id)).hasSize(2);
        assertThat(titles(treasurer, API)).hasSize(1);
    }

    /** Hint (b) of the developer, BR-21: two managers save another list of files at the same moment; the list is exactly the one of the winner. */
    @Test
    void twoManagersChangeTheFilesAtOnce() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 0; round < 8; round++) {
            String old = pdf(a);
            String ofA = pdf(a);
            String ofB = picture(b);
            String id = published(a, "fileIds", List.of(old));
            List<Integer> out = both(code(() -> change(a, id, 0, "fileIds", List.of(old, ofA))), code(() -> change(b, id, 0, "fileIds", List.of(ofB))));
            assertThat(out).as("round %d", round).containsExactlyInAnyOrder(200, 409);
            boolean aWon = out.getFirst() == 200;
            assertThat(files(a, id)).isEqualTo(aWon ? List.of(old, ofA) : List.of(ofB));
            assertThat(fileStatus(aWon ? ofB : ofA)).as("the file of the loser waits for another try").isEqualTo("PENDING");
            refused(download(a, id, aWon ? ofB : ofA), 404, "FILE_NOT_FOUND");
            assertThat(fileStatus(old)).isEqualTo(aWon ? "ATTACHED" : "REMOVED");
        }
    }

    /** AC-3.6: one upload for two notices at the same moment, or taken back while it is saved: it is on one notice or on none, and no save is half done. */
    @Test
    void oneUploadIsNeverOnTwoNoticesNorLostInASave() throws Exception {
        LoggedIn a = manager();
        for (int round = 0; round < 8; round++) {
            int before = count("notice", a);
            String file = pdf(a);
            assertThat(both(code(() -> create(a, form("fileIds", List.of(file)))), code(() -> create(a, form("fileIds", List.of(file), "publish", true)))))
                    .as("round %d", round).containsExactlyInAnyOrder(201, 404);
            assertThat(count("notice", a)).isEqualTo(before + 1);

            String taken = pdf(a);
            List<Integer> out = both(code(() -> create(a, form("fileIds", List.of(taken)))), code(() -> discard(a, taken)));
            assertThat(out).as("round %d", round).isIn(List.of(201, 404), List.of(404, 204));
            assertThat(fileStatus(taken)).isEqualTo(out.getFirst() == 201 ? "ATTACHED" : "REMOVED");
            assertThat(count("notice", a)).isEqualTo(before + (out.getFirst() == 201 ? 2 : 1));
        }
    }

    /** AC-11.3: a person who got the old text while it was being changed is never shown as a reader of the new one. */
    @Test
    void whoReadTheOldTextIsMarkedAlsoAtTheSameMoment() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        for (int round = 0; round < 15; round++) {
            String id = published(a, "text", "Old text");
            List<String> out = both(() -> open(o, id).andReturn().getResponse().getContentAsString(), () -> change(a, id, 0, "text", "New text").andReturn().getResponse().getContentAsString());
            assertThat(out.get(1)).contains("New text");
            boolean before = NoticeApiSupport.<List<Boolean>>read(fetch(a, API + "/" + id + "/reads", "show", "READ"), "$.items[*].beforeLastUpdate").getFirst();
            if (out.getFirst().contains("Old text")) {
                assertThat(before).as("round %d", round).isTrue();
            }
            open(o, id).andExpect(jsonPath("$.text").value("New text"));
            fetch(a, API + "/" + id + "/reads/summary").andExpect(jsonPath("$.read").value(1)).andExpect(jsonPath("$.readBeforeUpdate").value(0));
        }
    }

    /** AC-4.8 for the one write that {@code NoticeConcurrencyIT} leaves out: a file is not taken away by somebody who has just lost the role. */
    @Test
    void theRoleIsCheckedAfterTheLockAlsoForAFile() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.COMMITTEE_MEMBER);
        String file = pdf(a);
        String id = published(a, "fileIds", List.of(file));
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Integer> waiting = SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> {
                lock.acquire();
                Future<Integer> f = pool.submit(code(() -> removeFile(b, id, file, 0)));
                await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class) > 0);
                db.update("update society_member set roles = '{TREASURER}' where id = ?", b.member().getId());
                return f;
            }));
            assertThat(waiting.get()).isEqualTo(403);
        }
        assertThat(files(a, id)).containsExactly(file);
    }

    /** AC-12.1, 12.2, E-13: more than 10 notices in an hour: every Inbox item, 10 Normal pushes, and Urgent still goes. */
    @Test
    void theLimitOfPushesIsTheOneOfF010() throws Exception {
        phones.reset();
        PushTest.Clock.at(clock, LocalTime.NOON);
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        send(login.login(o.member(), "MOBILE"), put("/api/v1/me/devices/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        for (int i = 1; i <= 12; i++) {
            published(a, "title", "Notice " + i);
            nts.process(a.society().getId());
        }
        assertThat(nts.inboxOf(o.member().getId())).hasSize(12);
        assertThat(phones.sentTo(o.member().getId())).hasSize(10);
        published(a, "title", "Gas leak", "urgent", true);
        nts.process(a.society().getId());
        assertThat(phones.sentTo(o.member().getId())).hasSize(11).last().satisfies(p -> assertThat(p.title()).isEqualTo("Urgent notice"));
        phones.reset();
    }

    /** What no form sends: always an answer of the 400 family, nothing is saved, never a server error. */
    @Test
    void requestsThatNoFormSends() throws Exception {
        LoggedIn a = manager();
        String live = published(a);
        String ok = "\"category\":\"NEWS\",\"text\":\"Some text\"";
        for (String json : List.of("{\"title\":\"half \\ud800 emoji\"," + ok + "}", "{\"title\":\"a\\u0000b\\u0000c\"," + ok + "}", "{\"title\":[\"abc\"]," + ok + "}", "{\"title\":\"abc\",\"category\":7,\"text\":\"Some text\"}",
                "{\"title\":\"abc\"," + ok + ",\"showUntil\":\"2026-02-30\"}", "{\"title\":\"abc\"," + ok + ",\"showUntil\":\"+999999999-12-31\"}", "{\"title\":\"abc\"," + ok + ",\"fileIds\":[\"x\"]}",
                "{\"title\":\"abc\"," + ok + ",\"fileIds\":\"x\"}", "{\"title\":\"abc\"," + ok + ",\"publish\":\"maybe\"}", "null", "[]", "\"x\"", "")) {
            int status = send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(json)).andReturn().getResponse().getStatus();
            assertThat(status).as(json).isEqualTo(400);
        }
        for (String path : List.of(API + "/not-an-id", API + "/" + live + "/files/x", API + "/" + live + "/reads?show=", API + "?category=", API + "?page=-1", API + "?page=21474836&size=100",
                ALL + "?page=21474836&size=100", API + "/" + live + "/reads?page=21474836&size=100", API + "?unreadOnly=x", ALL + "?q=%F0%9F%98%80%F0%9F%98%80", API + "?q=%25%25%25")) {
            assertThat(send(a, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(java.net.URI.create(path))).andReturn().getResponse().getStatus()).as(path).isLessThan(500);
        }
        for (String body : List.of("{}", "{\"version\":null}", "{\"version\":-1}", "{\"version\":99999999999999999999}", "{\"version\":\"x\"}")) {
            for (String action : List.of("publish", "pin", "unpin", "withdraw")) {
                int status = send(a, post(API + "/" + live + "/" + action).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
                assertThat(status).as(action + body).isBetween(400, 409);
            }
        }
        assertThat(count("notice", a)).isEqualTo(1);
        assertThat(row(live)).containsEntry("version", 0L).containsEntry("status", "PUBLISHED");
    }

    /** F-008/BUG-3 (Minor, every paged list of the product): page x size above 2,147,483,647 is a server error. To be turned round with the fix: 400 or an empty page. */
    @Test
    void knownGap_aPageNumberBehindEveryListIsAServerError() throws Exception {
        LoggedIn a = manager();
        for (String path : List.of(API, ALL, "/api/v1/expenses")) {
            fetch(a, path + "?page=2147483647&size=100").andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        }
    }

    /** BR-6, AC-10.5: a notice of tomorrow's date does not exist; the last day is the day in India also when it is still yesterday in UTC. */
    @Test
    void theFirstHoursOfADayInIndia() throws Exception {
        LoggedIn a = manager();
        var day = today().plusDays(1);
        timeInIndia(day, "00:10:00"); // 18:40 of the day before in UTC
        LoggedIn m = again(a);
        invalid(create(m, form("showUntil", day.minusDays(1).toString(), "publish", true)), "showUntil");
        invalid(create(m, form("showUntil", day.plusDays(366).toString())), "showUntil");
        String id = published(m, "showUntil", day.toString());
        LoggedIn o = owner(a, "Asha Rao");
        assertThat(titles(o, API)).hasSize(1);
        timeInIndia(day, "23:59:59");
        open(again(o), id).andExpect(status().isOk());
        timeInIndia(day.plusDays(1), "00:00:01");
        refused(open(again(o), id), 404, "NOT_FOUND");
    }
}
