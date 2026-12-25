package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-009 T-16, AC-3.11, design R-9: the storage does not answer. */
class ComplaintPhotoStorageDownIT extends ComplaintApiSupport {

    @Test
    void onlyThePhotosAreMissing() throws Exception {
        LoggedIn handler = handler();
        LoggedIn raiser = owner(handler, "Ramesh Kulkarni");
        String photo = photo(raiser);
        String waiting = photo(raiser);
        String id = read(raise(raiser, form(null, "photoIds", List.of(photo))).andExpect(status().isCreated()), "$.id");
        store.failOn(Call.PUT, Call.GET, Call.EXISTS, Call.DELETE);

        refused(upload(raiser, TestPhotos.jpeg(40, 30)), 503, "FILE_STORAGE_UNAVAILABLE");
        String failed = db.queryForObject("select id::text from stored_file where society_id = ? and status = 'REMOVED'", String.class, raiser.society().getId());
        refused(raise(raiser, form(null, "photoIds", List.of(failed))), 404, "FILE_NOT_FOUND");
        raise(raiser, form(null)).andExpect(status().isCreated());

        int calls = store.calls();
        for (var view : List.of(fetch(raiser, MINE + "/" + id), fetch(handler, ALL + "/" + id))) {
            view.andExpect(status().isOk()).andExpect(jsonPath("$.description").value("It stops between two floors.")).andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].id").value(photo)).andExpect(jsonPath("$.photos[0].state").value("THERE"));
        }
        // a photo that is stored already needs no storage to be sent with a complaint
        raise(raiser, form(null, "photoIds", List.of(waiting))).andExpect(status().isCreated());
        assertThat(store.calls()).as("neither a complaint nor a save calls the storage").isEqualTo(calls);

        refused(download(raiser, MINE, id, photo), 503, "FILE_STORAGE_UNAVAILABLE");
        refused(download(handler, ALL, id, photo), 503, "FILE_STORAGE_UNAVAILABLE");
        // what is not his is not found without asking the storage
        calls = store.calls();
        refused(download(raiser, MINE, id, UUID.randomUUID()), 404, "FILE_NOT_FOUND");
        refused(download(owner(handler, "Neighbour"), MINE, id, photo), 404, "NOT_FOUND");
        assertThat(store.calls()).isEqualTo(calls);
        store.repair();
        download(raiser, MINE, id, photo).andExpect(status().isOk());
    }
}
