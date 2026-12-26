package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 T-18, AC-5.11: a file is opened only through the record it belongs to, also by somebody who may see both records. */
class ComplaintPhotoCrossIT extends ComplaintApiSupport {

    /** Raises complaints, enters expenses and writes notices. */
    LoggedIn me;
    String photo;
    String id;

    @BeforeEach
    void aComplaint() throws Exception {
        me = person(handler(), "Everything", Role.SOCIETY_ADMIN, Role.OWNER);
        link(me, flat(me), "OWNER", null);
        photo = photo(me);
        id = read(raise(me, form(null, "photoIds", List.of(photo))).andExpect(status().isCreated()), "$.id");
    }

    private String upload(String address) throws Exception {
        return read(send(me, multipart("/api/v1/" + address).file(new MockMultipartFile("file", "a.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)))).andExpect(status().isCreated()), "$.id");
    }

    private String create(String address, Map<String, Object> form) throws Exception {
        return read(send(me, post("/api/v1/" + address).header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content(body(form))).andExpect(status().isCreated()), "$.id");
    }

    private ResultActions removeMine(Object complaint, Object file) throws Exception {
        return send(me, delete(MINE + "/" + complaint + "/photos/" + file).header("Idempotency-Key", UUID.randomUUID()));
    }

    /** Neither opened nor taken away. */
    private void notAPhotoOf(Object complaint, Object file) throws Exception {
        refused(download(me, MINE, complaint, file), 404, "FILE_NOT_FOUND");
        refused(download(me, ALL, complaint, file), 404, "FILE_NOT_FOUND");
        refused(removeMine(complaint, file), 404, "FILE_NOT_FOUND");
        refused(step(me, ALL, complaint, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", file, "reason", "It shows a neighbour")), 404, "FILE_NOT_FOUND");
    }

    @Test
    void thePhotoOfAnotherComplaint() throws Exception {
        String ofAComment = photo(me);
        String other = read(raise(me, form(null)).andExpect(status().isCreated()), "$.id");
        ResultActions written = step(me, MINE, other, "comments", UUID.randomUUID(), Map.of("text", "Here", "photoIds", List.of(ofAComment))).andExpect(status().isCreated());
        String comment = read(written, "$.timeline[-1:].id").toString().replaceAll("[\\[\\]\"]", "");
        notAPhotoOf(other, photo);
        notAPhotoOf(id, ofAComment);
        // the id of the comment is no complaint
        refused(download(me, MINE, comment, ofAComment), 404, "NOT_FOUND");
        refused(download(me, ALL, comment, ofAComment), 404, "NOT_FOUND");
        download(me, MINE, other, ofAComment).andExpect(status().isOk());
        assertThat(List.of(fileStatus(photo), fileStatus(ofAComment))).containsOnly("ATTACHED");
    }

    @Test
    void billsAndNoticeFiles() throws Exception {
        String bill = upload("expense-files");
        String circular = upload("notice-files");
        String expense = create("expenses", Map.of("expenseDate", today().toString(), "category", "WATER", "vendor", "Tanker", "amount", "900", "fileIds", List.of(bill)));
        String notice = create("notices", Map.of("title", "Water supply off", "category", "WATER_ELECTRICITY", "text", "No water on Sunday.", "fileIds", List.of(circular), "publish", true));
        String waiting = photo(me);
        for (String file : List.of(bill, circular, waiting)) {
            notAPhotoOf(id, file);
        }
        // the id of the other record in place of the complaint
        refused(download(me, ALL, expense, bill), 404, "NOT_FOUND");
        refused(download(me, ALL, notice, circular), 404, "NOT_FOUND");
        // the other way round
        for (String file : List.of(photo, waiting)) {
            refused(fetch(me, "/api/v1/expenses/" + expense + "/files/" + file), 404, "FILE_NOT_FOUND");
            refused(fetch(me, "/api/v1/notices/" + notice + "/files/" + file), 404, "FILE_NOT_FOUND");
            refused(send(me, delete("/api/v1/expense-files/" + file)), 404, "FILE_NOT_FOUND");
            refused(send(me, delete("/api/v1/notice-files/" + file)), 404, "FILE_NOT_FOUND");
        }
        refused(fetch(me, "/api/v1/expenses/" + id + "/files/" + photo), 404, "NOT_FOUND");
        refused(fetch(me, "/api/v1/notices/" + id + "/files/" + photo), 404, "NOT_FOUND");
        // each through its own
        fetch(me, "/api/v1/expenses/" + expense + "/files/" + bill).andExpect(status().isOk());
        fetch(me, "/api/v1/notices/" + notice + "/files/" + circular).andExpect(status().isOk());
        download(me, MINE, id, photo).andExpect(status().isOk());
    }
}
