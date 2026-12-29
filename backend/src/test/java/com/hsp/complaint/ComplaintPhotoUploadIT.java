package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;

/** F-009 T-16, U1 and U2: the first upload address that residents can use. The rules of the file store itself: {@code FileStorageServiceIT}, {@code UploadTriesIT}. */
class ComplaintPhotoUploadIT extends ComplaintApiSupport {

    private int tries(LoggedIn who) {
        return db.queryForObject("select count(*) from upload_attempt where member_id = ?", Integer.class, who.member().getId());
    }

    /** AC-3.1. */
    @Test
    void aPhotoOfAResidentAndOfAHandler() throws Exception {
        LoggedIn handler = handler();
        for (LoggedIn who : List.of(handler, owner(handler, "Ramesh Kulkarni"))) {
            Map<String, Object> jpeg = read(upload(who, TestPhotos.jpeg(40, 30)).andExpect(status().isCreated()), "$");
            assertThat(jpeg).containsOnlyKeys("id", "kind", "width", "height").containsEntry("kind", "JPEG").containsEntry("width", 40).containsEntry("height", 30);
            upload(who, TestPhotos.png(30, 20)).andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("PNG"));
        }
        assertThat(db.queryForList("select distinct purpose || ' ' || status from stored_file where society_id = ?", String.class, handler.society().getId())).containsExactly("COMPLAINT_PHOTO PENDING");
    }

    /** AC-3.2, AC-3.3: the content decides; each refusal says why; nothing is stored; and each was a try (AC-1.1). */
    @Test
    void refusedByContent() throws Exception {
        LoggedIn handler = handler();
        Map<String, List<byte[]>> wrong = Map.of(
                "EMPTY", List.of(new byte[0]),
                "TYPE", List.of(TestPhotos.pdf("bill"), "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8), "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8),
                        TestPhotos.gif(5, 5), "\0\0\0\u0018ftypheic\0\0\0\0mif1heic".getBytes(StandardCharsets.ISO_8859_1), new byte[] {'M', 'Z', 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}),
                "UNREADABLE", List.of(Arrays.copyOf(TestPhotos.jpeg(40, 30), 60), TestPhotos.manyScans(1000)),
                "TOO_MANY_PIXELS", List.of(TestPhotos.hugePng(20_000, 20_000)));
        for (LoggedIn who : List.of(owner(handler, "Ramesh Kulkarni"), handler)) {
            int sent = 0;
            for (var reason : wrong.entrySet()) {
                for (byte[] bytes : reason.getValue()) {
                    refused(upload(who, bytes), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value(reason.getKey()))
                            // B-072 (AC-B072.4): a complaint takes no PDF, so the answer names none
                            .andExpect(jsonPath("$.detail").value("Use a photo (JPEG or PNG) that opens without a problem."));
                    sent++;
                }
            }
            refused(upload(who, Arrays.copyOf(TestPhotos.jpeg(40, 30), 5 * 1024 * 1024 + 1)), 413, "FILE_TOO_LARGE");
            assertThat(tries(who)).isEqualTo(sent + 1);
        }
        assertThat(count("stored_file", handler)).isZero();
        assertThat(TestStorage.keys("files/" + handler.society().getId() + "/")).isEmpty();
    }

    /** AC-3.13: whoever may raise a complaint, and handlers. Nobody else, and nothing of theirs is stored or counted. */
    @Test
    void whoMayUpload() throws Exception {
        LoggedIn handler = handler();
        byte[] good = TestPhotos.jpeg(40, 30);
        for (String[] r : new String[][] {{"OWNER", "OWNER"}, {"TENANT", "TENANT"}, {"FAMILY_MEMBER", "FAMILY"}}) {
            LoggedIn resident = person(handler, "Asha Rao", Role.valueOf(r[0]));
            refused(upload(resident, good), 403, "COMPLAINTS_NOT_LINKED");
            // not even what is wrong with the file
            refused(upload(resident, TestPhotos.pdf("bill")), 403, "COMPLAINTS_NOT_LINKED");
            UUID flat = flat(handler);
            link(resident, flat, r[1], null);
            upload(resident, good).andExpect(status().isCreated());
            moveOut(resident, flat);
            refused(upload(resident, good), 403, "COMPLAINTS_NOT_LINKED");
        }
        upload(person(handler, "Admin", Role.SOCIETY_ADMIN), good).andExpect(status().isCreated());
        LoggedIn treasurer = person(handler, "Treasurer", Role.TREASURER);
        refused(upload(treasurer, good), 403, "FORBIDDEN");
        LoggedIn withFlat = person(handler, "Treasurer with a flat", Role.TREASURER, Role.OWNER);
        link(withFlat, flat(handler), "OWNER", null);
        upload(withFlat, good).andExpect(status().isCreated());
        LoggedIn gone = owner(handler, "Deactivated");
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        assertThat(upload(gone, good).andReturn().getResponse().getStatus()).isIn(401, 403);
        upload(null, good).andExpect(status().isUnauthorized());
        assertThat(count("stored_file", handler)).isEqualTo(5);
        assertThat(tries(treasurer) + tries(gone)).isZero();
    }

    /** U2, and AC-3.10 for it: only an own photo that nothing uses; every other id is the same "not found". */
    @Test
    void takingBackAnUpload() throws Exception {
        LoggedIn handler = handler();
        LoggedIn me = owner(handler, "Ramesh Kulkarni");
        String mine = photo(me);
        String ofTheHandler = photo(handler);
        String elsewhere = photo(handler());
        LoggedIn manager = person(handler, "Admin", Role.SOCIETY_ADMIN);
        discard(manager, mine).andExpect(status().isNotFound());
        discard(null, mine).andExpect(status().isUnauthorized());
        refused(discard(person(handler, "Treasurer", Role.TREASURER), mine), 403, "FORBIDDEN");
        discard(me, mine).andExpect(status().isNoContent());
        String used = photo(me);
        raise(me, form(null, "photoIds", List.of(used))).andExpect(status().isCreated());
        for (Object wrong : List.of(mine, ofTheHandler, elsewhere, used, UUID.randomUUID())) {
            refused(discard(me, wrong), 404, "FILE_NOT_FOUND");
        }
        assertThat(List.of(fileStatus(mine), fileStatus(ofTheHandler), fileStatus(used))).containsExactly("REMOVED", "PENDING", "ATTACHED");
    }

    /** AC-1.1, AC-1.2 at this address: the 61st try is refused whatever is sent, and only this person waits. */
    @Test
    void the61stTryInAnHour() throws Exception {
        LoggedIn handler = handler();
        LoggedIn me = owner(handler, "Ramesh Kulkarni");
        for (int i = 0; i < 59; i++) {
            refused(upload(me, TestPhotos.pdf("bill")), 422, "FILE_REFUSED");
        }
        upload(me, TestPhotos.jpeg(40, 30)).andExpect(status().isCreated());
        for (byte[] any : List.of(TestPhotos.jpeg(40, 30), TestPhotos.pdf("bill"), new byte[0])) {
            int wait = read(refused(upload(me, any), 429, "RATE_LIMITED"), "$.retryAfterSeconds");
            assertThat(wait).isBetween(3_000, 3_601);
        }
        assertThat(tries(me)).isEqualTo(60);
        upload(owner(handler, "Sunita Rao"), TestPhotos.jpeg(40, 30)).andExpect(status().isCreated());
        upload(handler, TestPhotos.jpeg(40, 30)).andExpect(status().isCreated());
        clock.advance(Duration.ofMinutes(61));
        upload(again(me), TestPhotos.jpeg(40, 30)).andExpect(status().isCreated());
    }

    /** Three files of a person at a time, one of them at work: ten at the same moment, pressed again when refused (B-107), are all stored, none twice. */
    @Test
    void tenAtTheSameMoment() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        List<Integer> found = together(java.util.Collections.nCopies(10, (Callable<Integer>) () -> PressAgain.status(() -> upload(me, TestPhotos.jpeg(40, 30)).andReturn().getResponse())));
        assertThat(found).containsOnly(201);
        assertThat(count("stored_file", me)).isEqualTo(10);
    }
}
