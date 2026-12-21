package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/**
 * AC-5.5 and AC-19.4: the whole path with the real {@code EmailSender} and a real Mailpit. A person asks for the e-mail confirmation code
 * (N8), the mail is caught by Mailpit with the six digits, and the same code confirms the address (N9). Nothing else is sent.
 */
class NotificationMailpitIT extends MailpitSupport {

    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void codeMailIsCaughtAndTheCodeConfirmsTheAddress() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        String address = "asha." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        owner.update("update person set email = ?, email_confirmed_at = null where id = ?", address, in.person().getId());

        mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer())).andExpect(status().isAccepted());

        List<JsonNode> mails = mailsTo(address, 5000);
        assertThat(mails).hasSize(1);
        Matcher m = CODE.matcher(mails.get(0).get("Text").asString());
        assertThat(m.find()).as("six digits in the mail").isTrue();
        assertThat(mails.get(0).get("ReplyTo")).isEmpty();

        mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + m.group(1) + "\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(true));
        assertThat(mailsTo(address, 300)).hasSize(1);
    }
}
