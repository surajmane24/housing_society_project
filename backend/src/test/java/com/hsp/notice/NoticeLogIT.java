package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.delivery.RecordingPushSender;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** F-008 AC-13.4, 11.10: after every action, every error and the messages, the log has no title, text, reason, search, file name, file
 * content, storage address or name of a reader. */
@PushTest
@ExtendWith(OutputCaptureExtension.class)
class NoticeLogIT extends NoticeApiSupport {

    @Autowired NotificationTestSupport nts;
    @Autowired RecordingPushSender phones;

    @Test
    void theLogSaysNothingAboutANotice(CapturedOutput output) throws Exception {
        PushTest.Clock.at(clock, LocalTime.of(20, 0));
        phones.reset();
        LoggedIn a = person(manager(), "Zenobia Managerqq", Role.COMMITTEE_MEMBER);
        LoggedIn reader = owner(a, "Quentin Zorander");
        send(login.login(reader.member(), "MOBILE"), put("/api/v1/me/devices/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tokenqq-0123456789-0123456789\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        LoggedIn stranger = person(a, "Quentin Unlinked", Role.OWNER);
        String file = read(upload(a, "Filenameqq.pdf", "application/pdf", TestPhotos.pdf("Contentqq")).andExpect(status().isCreated()), "$.id");
        upload(a, "Filenameqq.html", "text/html", "<p>Contentqq".getBytes(StandardCharsets.UTF_8)).andExpect(status().is(422));
        Object[] secret = {"title", "Titleqq of it", "text", "Textqq of it", "fileIds", List.of(file)};
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form(secret)).andExpect(status().isCreated()), "$.id");
        create(a, key, form("title", "Titleqq other")).andExpect(status().isConflict());
        create(a, form("title", "Titleqq\u202E", "text", "x", "category", "FOODqq")).andExpect(status().isBadRequest());
        send(a, post(API).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Titleqq\", Textqq")).andExpect(status().isBadRequest());
        change(a, id, 9, secret).andExpect(status().isConflict());
        change(a, id, 0, "title", "Titleqq again", "text", "Textqq again", "fileIds", List.of(file)).andExpect(status().isOk());
        publish(a, id, 1, true).andExpect(status().isOk());
        publish(a, id, 1, true).andExpect(status().isConflict());
        String second = published(a, "title", "Titleqq of it", "text", "Textqq of it");
        nts.process(a.society().getId());
        assertThat(phones.sentTo(reader.member().getId())).as("the messages were sent while the log was watched").hasSize(2);
        open(reader, id).andExpect(status().isOk());
        open(stranger, id).andExpect(status().isForbidden());
        download(reader, id, file).andExpect(status().isOk());
        download(stranger, id, file).andExpect(status().isForbidden());
        store.failOn(FaultyObjectStore.Call.GET, FaultyObjectStore.Call.PUT);
        download(reader, id, file).andExpect(status().isServiceUnavailable());
        upload(a, "Filenameqq.pdf", "application/pdf", TestPhotos.pdf("Contentqq")).andExpect(status().isServiceUnavailable());
        String address = a.society().getId() + "/NOTICE_FILE";
        store.repair();
        for (String path : new String[] {API, ALL, API + "/" + id + "/reads"}) {
            fetch(a, path, "q", "qq").andExpect(status().isOk());
            fetch(a, path, "q", "Searchqq\u0000").andExpect(status().isBadRequest());
        }
        fetch(a, API + "/" + id + "/reads", "q", "Zorander").andExpect(status().isOk());
        fetch(a, API + "/" + id + "/reads/summary").andExpect(status().isOk());
        fetch(reader, API + "/" + id + "/reads").andExpect(status().isForbidden());
        fetch(a, API + "/audience").andExpect(status().isOk());
        pin(a, id, 2).andExpect(status().isOk());
        change(a, id, 3, "title", "Titleqq third", "text", "Textqq third", "fileIds", List.of(file)).andExpect(status().isOk());
        withdraw(a, id, 9, "Reasonqq").andExpect(status().isConflict());
        withdraw(a, id, 4, "Reasonqq\u202E").andExpect(status().isBadRequest());
        withdraw(a, id, 4, "Reasonqq").andExpect(status().isOk());
        withdraw(a, id, 5, "Reasonqq").andExpect(status().isConflict());
        removeFile(a, id, file, 5).andExpect(status().isNoContent());

        // a push that waits and is stopped
        clock.advance(Duration.ofHours(3));
        LoggedIn night = again(a);
        String third = published(night, "title", "Titleqq of it", "text", "Textqq of it");
        nts.process(a.society().getId());
        withdraw(night, third, 0, "Reasonqq").andExpect(status().isOk());
        clock.advance(Duration.ofHours(9));
        nts.process(a.society().getId());
        assertThat(phones.sentTo(reader.member().getId())).hasSize(2);
        open(again(reader), second).andExpect(status().isOk());

        String log = output.getAll();
        assertThat(log).contains("request completed");
        for (String s : new String[] {"Titleqq", "Textqq", "Reasonqq", "Searchqq", "FOODqq", "Zorander", "Unlinked", "Managerqq", "tokenqq", "Filenameqq", "Contentqq", address}) {
            assertThat(log).as("the log must not contain %s", s).doesNotContain(s);
        }
    }
}
