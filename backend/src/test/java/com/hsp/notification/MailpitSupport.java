package com.hsp.notification;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * TEST ONLY: a real Mailpit container (the image and version of {@code compose.yaml}, as {@code MailCatcherIT}) and the real
 * {@code EmailSender} (AC-5.5, AC-19.4). Every test class that extends this one shares one application context and one container.
 */
public abstract class MailpitSupport extends AbstractIntegrationTest {

    protected static final GenericContainer<?> MAILPIT = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.34.1")).withExposedPorts(1025, 8025);

    static {
        MAILPIT.start();
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
        registry.add("hsp.notification.email.sender", () -> "smtp");
    }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String base() {
        return "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025);
    }

    private static JsonNode get(String path) throws Exception {
        return JSON.readTree(HTTP.send(HttpRequest.newBuilder(URI.create(base() + path)).build(), HttpResponse.BodyHandlers.ofString()).body());
    }

    /** The full messages sent to an address (waits up to {@code waitMillis} for at least one; empty when none comes). */
    protected static List<JsonNode> mailsTo(String address, long waitMillis) throws Exception {
        long until = System.currentTimeMillis() + waitMillis;
        List<JsonNode> found;
        do {
            found = new ArrayList<>();
            for (JsonNode m : get("/api/v1/messages?limit=500").get("messages")) {
                for (JsonNode to : m.get("To")) {
                    if (to.get("Address").asString().equalsIgnoreCase(address)) {
                        found.add(get("/api/v1/message/" + m.get("ID").asString()));
                    }
                }
            }
            if (!found.isEmpty() || System.currentTimeMillis() >= until) {
                return found;
            }
            Thread.sleep(100);
        } while (true);
    }

    /** Nothing arrived for the address within the time (a short wait, so the test is not slow). */
    protected static boolean noMailTo(String address) throws Exception {
        return mailsTo(address, 700).isEmpty();
    }
}
