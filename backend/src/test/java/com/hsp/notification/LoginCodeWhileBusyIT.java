package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** B-046 (AC-B046.5): login codes have queues of their own, so a full queue of the message sender does not hold them up. */
class LoginCodeWhileBusyIT extends BusyDispatcherSupport {

    @Autowired AuthApi api;
    @Autowired RecordingLoginCodeSender codes;

    @Test
    void aLoginCodeGoesOutWhileTheQueueOfMessagesIsFull() throws Exception {
        Society busy = login.society();
        fillTheQueue(busy);
        askForCode(person(busy)).andExpect(status().isServiceUnavailable());
        for (Society society : List.of(busy, login.society())) {
            MobileNumber number = TestLogin.randomMobile();
            login.member(society, number, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
            api.requestCode(number, TestLogin.randomAddress()).andExpect(status().isAccepted());
            await().atMost(Duration.ofSeconds(10)).until(() -> codes.lastCode(number).isPresent());
            api.login(number, codes.lastCode(number).orElseThrow(), "WEB").andExpect(status().isOk());
        }
        assertThat(email.calls()).as("the messages still wait").hasSize(THREADS);
    }
}
