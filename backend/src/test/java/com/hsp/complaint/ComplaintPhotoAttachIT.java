package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 T-16: photos in the form of a complaint (AC-3.1, AC-3.10). */
class ComplaintPhotoAttachIT extends ComplaintApiSupport {

    /** An uploaded file of another feature. */
    private String otherFile(LoggedIn who, String address) throws Exception {
        return read(send(who, multipart("/api/v1/" + address).file(new MockMultipartFile("file", "a.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)))).andExpect(status().isCreated()), "$.id");
    }

    /** In the order of the form, in both views, and in the row. */
    @Test
    void threePhotosInTheOrderOfTheForm() throws Exception {
        LoggedIn handler = handler();
        LoggedIn me = owner(handler, "Ramesh Kulkarni");
        String png = read(upload(me, TestPhotos.png(30, 20)).andExpect(status().isCreated()), "$.id");
        List<String> ids = List.of(photo(me), png, photo(me));
        List<String> asked = List.of(ids.get(2), ids.get(1), ids.get(0));
        ResultActions raised = raise(me, form(null, "photoIds", asked)).andExpect(status().isCreated());
        String id = read(raised, "$.id");
        for (ResultActions view : List.of(raised, fetch(me, MINE + "/" + id), fetch(handler, ALL + "/" + id))) {
            boolean his = view != null && content(view).contains("statusVersion") && !content(view).contains("stateVersion");
            assertThat(ComplaintPhotoAttachIT.<List<String>>read(view, "$.photos[*].id")).isEqualTo(asked);
            assertThat(ComplaintPhotoAttachIT.<List<Integer>>read(view, "$.photos[*].place")).containsExactly(1, 2, 3);
            assertThat(ComplaintPhotoAttachIT.<Map<String, Object>>read(view, "$.photos[1]")).containsEntry("kind", "PNG").containsEntry("width", 30).containsEntry("height", 20).containsEntry("state", "THERE")
                    .containsEntry("mine", his);
            assertThat(ComplaintPhotoAttachIT.<List<Object>>read(view, "$.timeline[*].photos[*]")).isEmpty();
        }
        assertThat(row(id)).containsEntry("photo_count", 3);
        assertThat(db.queryForList("select audience || position || kind from complaint_photo where complaint_id = ?::uuid order by position", String.class, id)).containsExactly("ALL1JPEG", "ALL2PNG", "ALL3JPEG");
        assertThat(db.queryForList("select distinct created_by from complaint_photo where complaint_id = ?::uuid", String.class, id)).containsExactly(me.person().getId().toString());
        assertThat(ids).allSatisfy(p -> assertThat(fileStatus(p)).isEqualTo("ATTACHED"));
        assertThat(db.queryForObject("select detail::text from audit_log where target_id = ?::uuid and action = 'COMPLAINT_RAISED'", String.class, id)).contains("\"photos\": 3");
    }

    /** AC-3.10: one answer for every reason, and nothing is saved. */
    @Test
    void everyWrongIdIsNotFound() throws Exception {
        LoggedIn admin = person(handler(), "Admin", Role.SOCIETY_ADMIN);
        LoggedIn me = person(admin, "Handler with a flat", Role.SOCIETY_ADMIN, Role.OWNER);
        link(me, flat(admin), "OWNER", null);
        String used = photo(me);
        String id = read(raise(me, form(null, "photoIds", List.of(used))).andExpect(status().isCreated()), "$.id");
        String gone = photo(me);
        discard(me, gone).andExpect(status().isNoContent());
        String old = photo(me);
        db.update("update stored_file set created_at = created_at - interval '13 hours' where id = ?::uuid", old);
        String good = photo(me);
        Map<String, String> wrong = Map.of("of another person", photo(admin), "of another society", photo(handler()), "a bill", otherFile(me, "expense-files"), "a notice file", otherFile(me, "notice-files"),
                "of a complaint", used, "taken back", gone, "too old", old, "unknown", UUID.randomUUID().toString());
        String expected = null;
        for (var w : wrong.entrySet()) {
            ResultActions answer = refused(raise(me, form(null, "photoIds", List.of(good, w.getValue()))), 404, "FILE_NOT_FOUND");
            String said = ComplaintPhotoAttachIT.<String>read(answer, "$.detail") + read(answer, "$.title");
            expected = expected == null ? said : expected;
            assertThat(said).as(w.getKey()).isEqualTo(expected);
            assertThat(content(answer)).as(w.getKey()).doesNotContain(w.getValue());
        }
        assertThat(count("complaint", me)).isEqualTo(1);
        assertThat(count("complaint_photo", me)).isEqualTo(1);
        assertThat(row(id)).containsEntry("photo_count", 1);
        assertThat(fileStatus(good)).isEqualTo("PENDING");
        // the good one can still be sent, and the number of the complaint has no hole
        String next = read(raise(me, form(null, "photoIds", List.of(good))).andExpect(status().isCreated()), "$.id");
        assertThat(row(next)).containsEntry("number", 2L);
    }

    /** AC-3.2: a fourth photo; and lists that are no lists of photos. */
    @Test
    void wrongLists() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        List<String> four = List.of(photo(me), photo(me), photo(me), photo(me));
        invalid(raise(me, form(null, "photoIds", four)), "photoIds");
        invalid(raise(me, form(null, "photoIds", List.of(four.get(0), four.get(0)))), "photoIds");
        invalid(raise(me, form(null, "photoIds", Collections.singletonList(null))), "photoIds");
        invalid(raise(me, form(null, "photoIds", List.of(four.get(0), four.get(0)), "title", "x")), "photoIds", "title");
        for (Object none : List.of("x", List.of("not-an-id"), Map.of())) {
            raise(me, form(null, "photoIds", none)).andExpect(status().isBadRequest());
        }
        assertThat(count("complaint", me)).isZero();
        assertThat(four).allSatisfy(p -> assertThat(fileStatus(p)).isEqualTo("PENDING"));
        raise(me, form(null, "photoIds", List.of())).andExpect(status().isCreated()).andExpect(jsonPath("$.photos").isEmpty());
    }

    /** AC-2.6 with photos: the photos belong to the content of the form. */
    @Test
    void theSameFormTwice() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        UUID key = UUID.randomUUID();
        Map<String, Object> form = form(null, "photoIds", List.of(photo(me), photo(me)));
        List<Integer> found = together(Collections.nCopies(6, (Callable<Integer>) () -> raise(me, key, form).andReturn().getResponse().getStatus()));
        assertThat(found).filteredOn(s -> s == 201).hasSize(1);
        assertThat(found).filteredOn(s -> s == 200).hasSize(5);
        refused(raise(me, key, form(null)), 409, "COMPLAINT_ALREADY_SAVED");
        refused(raise(me, key, form(null, "photoIds", List.of(photo(me)))), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(count("complaint", me)).isEqualTo(1);
        assertThat(count("complaint_photo", me)).isEqualTo(2);
        UUID without = UUID.randomUUID();
        raise(me, without, form(null)).andExpect(status().isCreated());
        raise(me, without, form(null, "photoIds", List.of())).andExpect(status().isOk());
    }

    /** One photo in two forms at the same moment: one complaint has it. */
    @Test
    void onePhotoForTwoComplaints() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        Map<String, Object> form = form(null, "photoIds", List.of(photo(me)));
        Callable<Integer> call = () -> raise(me, form).andReturn().getResponse().getStatus();
        assertThat(both(call, call)).containsExactlyInAnyOrder(201, 404);
        assertThat(count("complaint", me)).isEqualTo(1);
    }
}
