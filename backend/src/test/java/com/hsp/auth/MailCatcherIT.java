package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * AC-8.5, Q1: with the local mail catcher as sender, a requested code can be read in Mailpit (here a real Mailpit
 * container, the same image and version as {@code compose.yaml}). The stand-in sender is switched off for this class.
 */
class MailCatcherIT extends AbstractIntegrationTest {

    static final GenericContainer<?> MAILPIT = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.34.1"))
            .withExposedPorts(1025, 8025);

    static {
        MAILPIT.start();
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
        registry.add("hsp.test.real-mail-sender", () -> "true");
    }

    @Autowired AuthApi api;
    @Autowired TestLogin login;

    @Test
    void theCodeCanBeReadInTheMailCatcherAndLogsInTheRegisteredPerson() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());

        String to = m.e164().substring(1) + "@otp.hsp.local";
        String text = null;
        HttpClient http = HttpClient.newHttpClient();
        JsonMapper json = JsonMapper.builder().build();
        for (int i = 0; i < 50 && text == null; i++) {
            String base = "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025);
            JsonNode list = json.readTree(http.send(HttpRequest.newBuilder(URI.create(base + "/api/v1/messages")).build(),
                    HttpResponse.BodyHandlers.ofString()).body());
            for (JsonNode message : list.get("messages")) {
                if (message.get("To").get(0).get("Address").asString().equals(to)) {
                    JsonNode full = json.readTree(http.send(HttpRequest.newBuilder(URI.create(base + "/api/v1/message/" + message.get("ID").asString())).build(),
                            HttpResponse.BodyHandlers.ofString()).body());
                    text = full.get("Text").asString();
                }
            }
            if (text == null) {
                Thread.sleep(100);
            }
        }
        assertThat(text).as("mail for %s", to).matches("(?s)[0-9]{6} is your HSP login code\\. Valid for 5 minutes\\. Do not share it with anyone\\.\\s*");
        String code = text.substring(0, 6);
        api.login(m, code, "WEB").andExpect(status().isOk());
    }
}
