package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 T-18, AC-3.12, AC-15.3: photos of a form that was never sent. */
class ComplaintPendingPhotosIT extends ComplaintApiSupport {

    @Autowired FilePurgeJob purge;

    private static List<String> keys(LoggedIn of) {
        return TestStorage.keys("files/" + of.society().getId() + "/COMPLAINT_PHOTO/");
    }

    /** For a resident and for a handler; photos for a complaint and for a comment are one purpose, so one count. */
    @Test
    void twentyWaitAndNoMore() throws Exception {
        LoggedIn handler = handler();
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        String id = read(raise(raiser, form(null)).andExpect(status().isCreated()), "$.id");
        for (LoggedIn who : List.of(raiser, handler)) {
            List<String> waiting = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                waiting.add(photo(who));
            }
            refused(upload(who, TestPhotos.jpeg(40, 30)), 409, "FILE_LIMIT_REACHED").andExpect(jsonPath("$.max").value(20));
            // one is used, one is taken back: two places
            if (who == raiser) {
                step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Here", "photoIds", List.of(waiting.get(0)))).andExpect(status().isCreated());
            } else {
                step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "Here", "photoIds", List.of(waiting.get(0)))).andExpect(status().isCreated());
            }
            discard(who, waiting.get(1)).andExpect(status().isNoContent());
            photo(who);
            photo(who);
            refused(upload(who, TestPhotos.jpeg(40, 30)), 409, "FILE_LIMIT_REACHED");
        }
        upload(owner(handler, "Neighbour"), TestPhotos.jpeg(40, 30)).andExpect(status().isCreated());
    }

    @Test
    void anAbandonedPhotoIsDeletedWithin24Hours() throws Exception {
        LoggedIn raiser = owner(handler(), "Ramesh Kulkarni");
        String used = photo(raiser);
        String id = read(raise(raiser, form(null, "photoIds", List.of(used))).andExpect(status().isCreated()), "$.id");
        String abandoned = photo(raiser);
        String back = photo(raiser);
        discard(raiser, back).andExpect(status().isNoContent());
        db.update("update stored_file set created_at = created_at - interval '13 hours' where society_id = ?", raiser.society().getId());
        String fresh = photo(raiser);
        refused(raise(raiser, form(null, "photoIds", List.of(abandoned))), 404, "FILE_NOT_FOUND"); // not even before the job ran
        assertThat(keys(raiser)).hasSize(4);
        purge.runOnce();
        assertThat(keys(raiser)).allMatch(k -> k.endsWith(used) || k.endsWith(fresh)).hasSize(2);
        assertThat(List.of(fileStatus(abandoned), fileStatus(back), fileStatus(used), fileStatus(fresh))).containsExactly("PURGED", "PURGED", "ATTACHED", "PENDING");
        download(raiser, MINE, id, used).andExpect(status().isOk());
        raise(raiser, form(null, "photoIds", List.of(fresh))).andExpect(status().isCreated());
    }
}
