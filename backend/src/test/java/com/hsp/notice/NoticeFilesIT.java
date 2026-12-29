package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** F-008 US-3 and the files of US-9 and US-10 (N11 to N14). The rules of the file store itself are in {@code FileStorageServiceIT}. */
class NoticeFilesIT extends NoticeApiSupport {

    @Autowired FilePurgeJob purge;

    private static List<String> kept(ResultActions answer) throws Exception {
        return read(answer.andExpect(status().isOk()), "$.files[*].id");
    }

    /** AC-3.1, 8.1, 7.1, 9.1: five files, in the order chosen; the feed counts pictures and PDFs, the list all files. */
    @Test
    void fiveFilesOfThreeKinds() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String png = read(upload(a, "plan.png", "image/png", TestPhotos.png(30, 20)).andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("PNG"))
                .andExpect(jsonPath("$.width").value(30)).andExpect(jsonPath("$.height").value(20)).andExpect(jsonPath("$.sizeBytes").isNumber()), "$.id");
        List<String> ids = List.of(pdf(a), picture(a), png, pdf(a), picture(a));
        String without = published(a, "title", "No files");
        String id = published(a, "fileIds", ids);
        ResultActions seen = open(o, id).andExpect(jsonPath("$.files[0].kind").value("PDF")).andExpect(jsonPath("$.files[0].width").doesNotExist())
                .andExpect(jsonPath("$.files[1].kind").value("JPEG")).andExpect(jsonPath("$.files[1].width").value(40)).andExpect(jsonPath("$.files[2].kind").value("PNG"));
        assertThat(kept(seen)).isEqualTo(ids);
        assertThat(NoticeApiSupport.<List<Integer>>read(seen, "$.files[*].position")).containsExactly(1, 2, 3, 4, 5);
        ResultActions feed = fetch(o, API).andExpect(jsonPath("$.items[0].id").value(id));
        assertThat(NoticeApiSupport.<List<Integer>>read(feed, "$.items[*].pictures")).containsExactly(3, 0);
        assertThat(NoticeApiSupport.<List<Integer>>read(feed, "$.items[*].pdfs")).containsExactly(2, 0);
        assertThat(NoticeApiSupport.<List<Integer>>read(fetch(a, ALL), "$.items[*].files")).containsExactly(5, 0);
        open(a, without).andExpect(jsonPath("$.manage.actions.removeFiles").value(false)).andExpect(jsonPath("$.manage.actions.addFiles").value(true));
        open(a, id).andExpect(jsonPath("$.manage.actions.removeFiles").value(true));
        // a sixth file: refused before anything else, nothing is saved
        List<String> six = new ArrayList<>(ids);
        six.add(pdf(a));
        invalid(change(a, id, 0, "fileIds", six), "fileIds");
        assertThat(kept(open(a, id))).isEqualTo(ids);
    }

    /** AC-3.2: the content decides, not the name or the claimed type. */
    @Test
    void refusedByContent() throws Exception {
        LoggedIn a = manager();
        for (byte[] wrong : List.of("<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8), "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8),
                TestPhotos.gif(5, 5), "\0\0\0\u0018ftypheic\0\0\0\0mif1heic".getBytes(StandardCharsets.ISO_8859_1), new byte[] {'M', 'Z', 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12},
                TestPhotos.fullDetailHuge(), TestPhotos.manyScans(1000))) {
            refused(upload(a, "notice.pdf", "application/pdf", wrong), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").isNotEmpty());
        }
        refused(upload(a, "notice.pdf", "application/pdf", new byte[0]), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("EMPTY"));
        refused(upload(a, "notice.pdf", "application/pdf", java.util.Arrays.copyOf(TestPhotos.pdf("large"), 5 * 1024 * 1024 + 1)), 413, "FILE_TOO_LARGE");
        assertThat(count("stored_file", a)).isZero();
    }

    /** AC-3.4: no place, camera, comment or name survives; the download has a made name with the day of the notice. */
    @Test
    void noMetadataNoName() throws Exception {
        LocalDate day = today().plusDays(1);
        timeInIndia(day, "01:30:00"); // in UTC it is still the day before
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String photo = read(upload(a, "IMG_1.jpg", "image/jpeg", TestPhotos.phoneJpeg(TestPhotos.picture(400, 300, BufferedImage.TYPE_INT_RGB), 6)).andExpect(status().isCreated()), "$.id");
        ResultActions sent = upload(a, "Flat 302 legal notice.pdf", "application/pdf", TestPhotos.pdf("one")).andExpect(status().isCreated());
        assertThat(List.of(sent.andReturn().getResponse().getContentAsString())).noneMatch(NoticeFilesIT::holdsAName);
        String pdf = read(sent, "$.id");
        String id = published(a, "fileIds", List.of(photo, pdf));
        byte[] back = download(o, id, photo).andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Content-Disposition", containsString("notice-" + day + "-1.jpg"))).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(back, StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT, "Exif");
        BufferedImage upright = ImageIO.read(new ByteArrayInputStream(back));
        assertThat(List.of(upright.getWidth(), upright.getHeight())).containsExactly(300, 400);
        download(o, id, pdf).andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("notice-" + day + "-2.pdf")));
        assertThat(db.queryForList("select row_to_json(f)::text from stored_file f where society_id = ?", String.class, a.society().getId())).hasSize(2).noneMatch(NoticeFilesIT::holdsAName);
        // a draft has no day of publishing yet: the day it was written
        String draft = draft(a, "fileIds", List.of(pdf(a)));
        String file = read(open(a, draft), "$.files[0].id");
        download(a, draft, file).andExpect(header().string("Content-Disposition", containsString("notice-" + day + "-1.pdf")));
    }

    /** Any part of the two file names that cannot stand in an id, a hash or a time by chance; "302" alone can. */
    private static boolean holdsAName(String text) {
        String t = text.toLowerCase(java.util.Locale.ROOT);
        return java.util.stream.Stream.of("flat 302", "flat", "302 legal", "legal", "notice.pdf", "img_1", "img", ".jpg", ".pdf").anyMatch(t::contains);
    }

    /** AC-9.8. */
    @Test
    void downloadHeaders() throws Exception {
        LoggedIn a = manager();
        String file = pdf(a);
        String id = published(a, "fileIds", List.of(file));
        download(owner(a, "Asha Rao"), id, file).andExpect(status().isOk()).andExpect(header().string("Content-Disposition", startsWith("attachment;")))
                .andExpect(header().string("Cache-Control", containsString("no-store"))).andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox")).andExpect(header().string("Cross-Origin-Resource-Policy", "same-site"));
    }

    /** AC-3.5, 10.2: only managers upload; nobody reaches a file without a login. */
    @Test
    void onlyManagersUpload() throws Exception {
        LoggedIn a = manager();
        String waiting = pdf(a);
        String used = pdf(a);
        String id = published(a, "fileIds", List.of(used));
        for (Role role : List.of(Role.TREASURER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn other = person(a, "Asha Rao", role);
            link(other, flat(a), role == Role.TENANT ? "TENANT" : role == Role.FAMILY_MEMBER ? "FAMILY" : "OWNER", null);
            refused(upload(other, "x.pdf", "application/pdf", TestPhotos.pdf("x")), 403, "FORBIDDEN");
            refused(discard(other, waiting), 403, "FORBIDDEN");
            refused(removeFile(other, id, used, 0), 403, "FORBIDDEN");
            download(other, id, used).andExpect(status().isOk());
        }
        upload(null, "x.pdf", "application/pdf", TestPhotos.pdf("x")).andExpect(status().isUnauthorized());
        discard(null, waiting).andExpect(status().isUnauthorized());
        download(null, id, used).andExpect(status().isUnauthorized());
        removeFile(null, id, used, 0).andExpect(status().isUnauthorized());
        assertThat(count("stored_file", a)).isEqualTo(2);
        assertThat(fileStatus(used)).isEqualTo("ATTACHED");
    }

    /** AC-3.6: another person, another society, another purpose, another notice: "not found", and nothing is saved. */
    @Test
    void foreignFileIds() throws Exception {
        LoggedIn a = person(manager(), "Asha Rao", Role.SOCIETY_ADMIN);
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String ofB = pdf(b);
        String elsewhere = pdf(manager());
        String bill = bill(a);
        String used = pdf(a);
        String first = published(a, "fileIds", List.of(used));
        String gone = pdf(a);
        discard(a, gone).andExpect(status().isNoContent());
        String mine = pdf(a);
        String draft = draft(a);
        int before = count("notice", a);
        for (String wrong : List.of(ofB, elsewhere, bill, used, gone, UUID.randomUUID().toString())) {
            refused(create(a, form("fileIds", List.of(mine, wrong))), 404, "FILE_NOT_FOUND");
            refused(create(a, form("fileIds", List.of(mine, wrong), "publish", true)), 404, "FILE_NOT_FOUND");
            refused(change(a, draft, 0, "title", "Another title", "fileIds", List.of(mine, wrong)), 404, "FILE_NOT_FOUND");
        }
        assertThat(count("notice", a)).isEqualTo(before);
        assertThat(row(draft)).containsEntry("version", 0L).containsEntry("title", "Water supply off");
        assertThat(fileStatus(mine)).isEqualTo("PENDING");
        assertThat(kept(open(a, first))).containsExactly(used);
    }

    private String bill(LoggedIn who) throws Exception {
        return read(send(who, multipart("/api/v1/expense-files").file(new MockMultipartFile("file", "b.pdf", "application/pdf", TestPhotos.pdf("bill")))).andExpect(status().isCreated()), "$.id");
    }

    /** AC-10.8: a file is read only through its own owner. */
    @Test
    void aFileOnlyThroughItsOwnNotice() throws Exception {
        LoggedIn a = person(manager(), "Asha Rao", Role.SOCIETY_ADMIN);
        String file = pdf(a);
        String id = published(a, "fileIds", List.of(file));
        String other = published(a, "fileIds", List.of(pdf(a)));
        String bill = bill(a);
        String expense = read(send(a, post("/api/v1/expenses").header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expenseDate\":\"" + today() + "\",\"category\":\"WATER\",\"vendor\":\"Tanker\",\"amount\":\"900\",\"fileIds\":[\"" + bill + "\"]}")).andExpect(status().isCreated()), "$.id");
        refused(download(a, id, bill), 404, "FILE_NOT_FOUND");
        refused(download(a, other, file), 404, "FILE_NOT_FOUND");
        refused(download(a, expense, bill), 404, "NOT_FOUND");
        refused(fetch(a, "/api/v1/expenses/" + expense + "/files/" + file), 404, "FILE_NOT_FOUND");
        refused(fetch(a, "/api/v1/expenses/" + id + "/files/" + file), 404, "NOT_FOUND");
        refused(removeFile(a, id, bill, 0), 404, "FILE_NOT_FOUND");
        fetch(a, "/api/v1/expenses/" + expense + "/files/" + bill).andExpect(status().isOk());
        refused(download(a, id, pdf(a)), 404, "FILE_NOT_FOUND"); // uploaded, on no notice: unreadable even for its uploader
        // another society, also as its manager
        refused(download(manager(), id, file), 404, "NOT_FOUND");
        refused(removeFile(manager(), id, file, 0), 404, "NOT_FOUND");
    }

    /** AC-3.7, 6.2: in every status; unreadable at once, deleted by the job, one audit row without a name. */
    @Test
    void aFileIsTakenAwayInEveryStatus() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        LoggedIn o = owner(a, "Asha Rao");
        String first = pdf(a);
        String second = picture(a);
        String third = pdf(a);
        String fourth = pdf(a);
        String id = draft(a, "showUntil", today().toString(), "fileIds", List.of(first, second, third, fourth));
        refused(removeFile(b, id, first, 7), 409, "CONCURRENT_MODIFICATION");
        removeFile(b, id, first, 0).andExpect(status().isNoContent());
        assertThat(kept(open(a, id).andExpect(jsonPath("$.updatedAt").doesNotExist()).andExpect(jsonPath("$.manage.changedBy.name").value("Ravi Kale")))).containsExactly(second, third, fourth);
        publish(a, id, 1, false).andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(3));
        open(o, id).andExpect(jsonPath("$.updatedAt").doesNotExist());

        removeFile(a, id, second, 2).andExpect(status().isNoContent());
        refused(download(o, id, second), 404, "FILE_NOT_FOUND");
        refused(removeFile(a, id, second, 3), 404, "FILE_NOT_FOUND");
        open(o, id).andExpect(jsonPath("$.updatedAt").exists()).andExpect(jsonPath("$.files.length()").value(2)).andExpect(jsonPath("$.files[0].position").value(3));

        clock.advance(Duration.ofDays(1)); // expired
        LoggedIn late = again(a);
        removeFile(late, id, third, 3).andExpect(status().isNoContent());
        withdraw(late, id, 4, "Wrong date").andExpect(status().isOk()).andExpect(jsonPath("$.manage.actions.removeFiles").value(true)).andExpect(jsonPath("$.manage.actions.addFiles").value(false));
        refused(change(late, id, 5, "fileIds", List.of(pdf(late))), 409, "NOTICE_WITHDRAWN"); // nothing is added any more
        Object updated = row(id).get("content_changed_at");
        removeFile(late, id, fourth, 5).andExpect(status().isNoContent());
        open(late, id).andExpect(jsonPath("$.files").isEmpty()).andExpect(jsonPath("$.manage.actions.removeFiles").value(false)).andExpect(jsonPath("$.manage.withdrawReason").value("Wrong date"));
        assertThat(row(id)).as("nobody reads it any more").containsEntry("content_changed_at", updated);

        assertThat(audit(a).stream().filter(r -> r.get("action").equals("NOTICE_FILE_REMOVED")).map(r -> ((String) r.get("detail")).replace(" ", "")))
                .containsExactly("{\"kind\":\"PDF\",\"position\":1}", "{\"kind\":\"JPEG\",\"position\":2}", "{\"kind\":\"PDF\",\"position\":3}", "{\"kind\":\"PDF\",\"position\":4}");
        String prefix = "files/" + a.society().getId() + "/NOTICE_FILE/";
        for (String f : List.of(first, second, third, fourth)) {
            assertThat(TestStorage.keys(prefix + f)).hasSize(1);
        }
        clock.reset(); // the database refuses a purge from the future
        purge.runOnce();
        for (String f : List.of(first, second, third, fourth)) {
            assertThat(TestStorage.keys(prefix + f)).as("really deleted").isEmpty();
            assertThat(fileStatus(f)).isEqualTo("PURGED");
        }
    }

    /** AC-6.1, 6.2, 6.7: a changed list of files is a change of the content; the same list is none. */
    @Test
    void aChangeOfTheFilesIsAContentChange() throws Exception {
        LoggedIn a = manager();
        String one = pdf(a);
        String two = pdf(a);
        String id = published(a, "fileIds", List.of(one, two));
        change(a, id, 0, "category", "NEWS", "fileIds", List.of(one, two)).andExpect(status().isOk()).andExpect(jsonPath("$.updatedAt").doesNotExist());
        String three = picture(a);
        assertThat(kept(change(a, id, 1, "category", "NEWS", "fileIds", List.of(two, three)).andExpect(jsonPath("$.updatedAt").exists()))).as("the order of the form (B-069)").containsExactly(two, three);
        assertThat((String) audit(a).getLast().get("detail")).contains("[\"files\"]", "\"filesAdded\": 1", "\"filesRemoved\": 1");
        assertThat(fileStatus(one)).isEqualTo("REMOVED");
        change(a, id, 2, "category", "NEWS", "fileIds", null).andExpect(status().isOk()).andExpect(jsonPath("$.files").isEmpty());
    }

    /** AC-B069.1, .3: the first of three is taken away and one is added at the end: it is the last one, for the committee and for residents. Another order is a change too. */
    @Test
    void theFilesStandInTheOrderOfTheForm() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String one = pdf(a);
        String two = pdf(a);
        String three = pdf(a);
        String id = published(a, "fileIds", List.of(one, two, three));
        String added = picture(a);
        change(a, id, 0, "fileIds", List.of(two, three, added)).andExpect(status().isOk());
        for (LoggedIn who : List.of(a, o)) {
            open(who, id).andExpect(status().isOk()).andExpect(jsonPath("$.files[*].id", contains(two, three, added)));
        }
        change(a, id, 1, "fileIds", List.of(added, two, three)).andExpect(status().isOk());
        open(o, id).andExpect(jsonPath("$.files[*].id", contains(added, two, three)));
        assertThat((String) audit(a).getLast().get("detail")).contains("[\"files\"]", "\"filesAdded\": 0", "\"filesRemoved\": 0");
    }

    /** AC-2.6, 2.7: a deleted draft loses its files; the same form sent twice is one notice with its files. */
    @Test
    void aDeletedDraftLosesItsFiles() throws Exception {
        LoggedIn a = manager();
        String file = pdf(a);
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form("fileIds", List.of(file))).andExpect(status().isCreated()), "$.id");
        create(a, key, form("fileIds", List.of(file))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.files.length()").value(1));
        refused(create(a, key, form("fileIds", List.of())), 409, "NOTICE_ALREADY_SAVED");
        remove(a, id, 0).andExpect(status().isNoContent());
        refused(download(a, id, file), 404, "NOT_FOUND");
        assertThat((String) audit(a).getFirst().get("detail")).contains("\"files\": 1");
        assertThat((String) audit(a).getLast().get("detail")).contains("\"filesRemoved\": 1");
        purge.runOnce();
        assertThat(fileStatus(file)).isEqualTo("PURGED");
        assertThat(TestStorage.keys("files/" + a.society().getId() + "/NOTICE_FILE/" + file)).isEmpty();
    }

    /** AC-5.9, 10.9: a kept address gives nothing after the last day, a withdrawal, a removed file or the end of the flat link. */
    @Test
    void aKeptAddressGivesNothing() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String file = pdf(a);
        LocalDate last = today().plusDays(1);
        String id = published(a, "showUntil", last.toString(), "fileIds", List.of(file));
        timeInIndia(last, "23:58:00");
        LoggedIn late = again(o);
        open(late, id).andExpect(status().isOk());
        download(late, id, file).andExpect(status().isOk());
        timeInIndia(last.plusDays(1), "00:01:00");
        refused(download(late, id, file), 404, "NOT_FOUND");
        LoggedIn m = again(a);
        download(m, id, file).andExpect(status().isOk());
        // live again, then withdrawn
        change(m, id, 0, "showUntil", null, "fileIds", List.of(file)).andExpect(status().isOk());
        download(late, id, file).andExpect(status().isOk());
        withdraw(m, id, 1, "Wrong date").andExpect(status().isOk());
        refused(download(late, id, file), 404, "NOT_FOUND");
        refused(download(again(person(a, "Tara Kale", Role.TREASURER)), id, file), 404, "NOT_FOUND");
        download(m, id, file).andExpect(status().isOk());
        // moved out
        String second = pdf(m);
        String live = published(m, "fileIds", List.of(second));
        download(late, live, second).andExpect(status().isOk());
        db.update("update flat_link set moved_out_on = coalesce(moved_in_on, current_date), end_reason = 'MOVED_OUT' where member_id = ?", o.member().getId());
        refused(download(late, live, second), 403, "NOTICES_NOT_LINKED");
    }

    /** AC-3.9, 9.9: the text opens and the reading counts; a save does not need the storage; an upload is refused and nothing is saved with it. */
    @Test
    void whenTheStorageIsDown() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String file = pdf(a);
        String id = published(a, "fileIds", List.of(file));
        store.failOn(Call.PUT, Call.GET);
        refused(upload(a, "x.pdf", "application/pdf", TestPhotos.pdf("y")), 503, "FILE_STORAGE_UNAVAILABLE");
        open(o, id).andExpect(status().isOk()).andExpect(jsonPath("$.text").value("No water on Sunday\nfrom 10 to 12.")).andExpect(jsonPath("$.files.length()").value(1));
        assertThat(receipts(id)).hasSize(1);
        refused(download(o, id, file), 503, "FILE_STORAGE_UNAVAILABLE");
        String failed = db.queryForObject("select id::text from stored_file where society_id = ? and status = 'REMOVED'", String.class, a.society().getId());
        refused(create(a, form("fileIds", List.of(failed))), 404, "FILE_NOT_FOUND");
        change(a, id, 0, "title", "Water supply on", "fileIds", List.of(file)).andExpect(status().isOk());
    }

    /** AC-3.11: 20 files that wait, then no more; an abandoned one is deleted. */
    @Test
    void abandonedUploads() throws Exception {
        LoggedIn a = manager();
        String first = pdf(a);
        for (int i = 1; i < 20; i++) {
            pdf(a);
        }
        refused(upload(a, "x.pdf", "application/pdf", TestPhotos.pdf("21")), 409, "FILE_LIMIT_REACHED");
        db.update("update stored_file set created_at = created_at - interval '13 hours' where society_id = ?", a.society().getId());
        refused(create(a, form("fileIds", List.of(first))), 404, "FILE_NOT_FOUND");
        pdf(a);
        purge.runOnce();
        assertThat(fileStatus(first)).isEqualTo("PURGED");
        assertThat(TestStorage.keys("files/" + a.society().getId() + "/NOTICE_FILE/")).hasSize(1);
    }

    /** BR-21: two managers take the same file away, or change the notice, at the same moment: one wins. */
    @Test
    void twoManagersAtOnce() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int round = 0; round < 5; round++) {
            String file = pdf(a);
            String other = pdf(a);
            String id = published(a, "fileIds", List.of(file, other));
            List<Integer> answers = both(() -> removeFile(a, id, file, 0).andReturn().getResponse().getStatus(), () -> removeFile(b, id, other, 0).andReturn().getResponse().getStatus());
            assertThat(answers).containsExactlyInAnyOrder(204, 409);
            assertThat(kept(open(a, id))).hasSize(1);
        }
    }
}
