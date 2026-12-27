package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * F-025 AC-14.1 to 14.5, 4.8, design 7.2 (login part; the changes of an address come with slice D). Logins over a real HTTP connection with every logger
 * at the level TRACE; then the codes, the addresses, the numbers and the hash of the address are searched in every log line, in every answer, and in
 * every text column of the tables that could keep one.
 */
@ExtendWith(OutputCaptureExtension.class)
class NoSecretAnywhereIT extends AbstractIntegrationTest {

    private static final List<String> TABLES = List.of("audit_log", "notification", "inbox_item", "delivery", "delivery_attempt", "notification_request", "login_code",
            "email_confirmation");

    @LocalServerPort int port;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired HmacHasher hasher;
    final JdbcTemplate owner = OwnerJdbc.template();
    private final HttpClient http = HttpClient.newHttpClient();
    private final List<String> answers = new ArrayList<>();
    /** The code requests of this test: other tests leave their own rows in the shared table. */
    private final List<UUID> requests = new ArrayList<>();

    @AfterEach
    void clean() {
        sender.reset();
        owner.update("delete from mail_daily_count");
    }

    private String call(String path, String body) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        answers.add(r.headers().map() + " " + r.body());
        return r.body();
    }

    private String ask(MobileNumber m) throws Exception {
        String id = JsonPath.read(call("/api/v1/auth/otp", "{\"mobile\":\"" + m.e164() + "\"}"), "$.codeRequestId");
        requests.add(UUID.fromString(id));
        return id;
    }

    private String enter(String id, MobileNumber m, String code) throws Exception {
        return call("/api/v1/auth/login", "{\"codeRequestId\":\"" + id + "\",\"mobile\":\"" + m.e164() + "\",\"code\":\"" + code + "\",\"client\":\"WEB\"}");
    }

    @Test
    void noCodeNoAddressAndNoNumberIsLeftBehindByALogin(CapturedOutput output) throws Exception {
        Society society = login.society();
        Society greedy = login.society();
        List<Member> people = new ArrayList<>();
        for (Society s : List.of(society, society, society, greedy)) {
            people.add(login.member(s, TestLogin.randomMobile(), "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE));
        }
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'LOGIN', ?, 200000)", LocalDate.ofInstant(Instant.now(), ZoneId.of("Asia/Kolkata")),
                greedy.getId());
        List<MobileNumber> numbers = people.stream().map(p -> p.getPerson().getMobile()).toList();
        List<String> codes = new ArrayList<>();

        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        try {
            // a wrong code and a right one; a code that is not used; a failed send; a society without a place
            String id = ask(numbers.get(0));
            String code = sender.lastCode(numbers.get(0)).orElseThrow();
            codes.add(code);
            assertThat(enter(id, numbers.get(0), code.equals("918273") ? "918274" : "918273")).contains("OTP_INCORRECT");
            assertThat(enter(id, numbers.get(0), code)).contains("accessToken");
            ask(numbers.get(1));
            codes.add(sender.lastCode(numbers.get(1)).orElseThrow());
            sender.failWith(new IllegalStateException("550 " + TestPeople.emailOf(numbers.get(2)) + " refused, code " + code));
            ask(numbers.get(2));
            sender.reset();
            ask(numbers.get(3));
        } finally {
            root.setLevel(before);
        }
        String log = output.getAll().substring(start);
        assertThat(log).as("the log was really at TRACE").contains("TRACE").contains("A login code could not be sent (IllegalStateException)")
                .contains("The society " + greedy.getId() + " has used its share");

        Map<String, String> secrets = new LinkedHashMap<>();
        codes.forEach(c -> secrets.put("code " + secrets.size(), c));
        for (MobileNumber m : numbers) {
            String address = TestPeople.emailOf(m);
            secrets.put("address " + secrets.size(), address);
            secrets.put("number " + secrets.size(), m.e164().substring(3));
        }
        Map<String, List<String>> found = new LinkedHashMap<>();
        secrets.forEach((name, secret) -> {
            // six digits can be part of a longer number (nanoseconds, a UUID): the code counts when it stands alone
            var pattern = java.util.regex.Pattern.compile(name.startsWith("code") ? "(?<![0-9a-fA-F.-])" + secret + "(?![0-9a-fA-F-])" : java.util.regex.Pattern.quote(secret),
                    java.util.regex.Pattern.CASE_INSENSITIVE);
            log.lines().filter(l -> pattern.matcher(l).find()).forEach(l -> found.computeIfAbsent(name.split(" ")[0] + " in the log",
                    k -> new ArrayList<>()).add(l.substring(0, Math.min(l.length(), 300))));
            answers.stream().filter(a -> pattern.matcher(a).find()).forEach(a -> found.computeIfAbsent(name.split(" ")[0] + " in an answer", k -> new ArrayList<>()).add(a));
            for (String table : TABLES) {
                String columns = owner.queryForList("select column_name from information_schema.columns where table_schema = 'public' and table_name = ? and data_type in"
                        + " ('character varying', 'text', 'character', 'jsonb', 'json')", String.class, table).stream().map(c -> "coalesce(" + c + "::text, '')")
                        .collect(Collectors.joining(" || ' ' || "));
                assertThat(columns).as(table).isNotEmpty();
                owner.queryForList("select " + columns + " from " + table + " where (" + columns + ") ilike ?", String.class, "%" + secret + "%").stream()
                        .filter(row -> pattern.matcher(row).find()).forEach(row -> found.computeIfAbsent(name.split(" ")[0] + " in " + table, k -> new ArrayList<>()).add(row));
            }
        });
        assertThat(found).isEmpty();

        // the line of a used-up share holds no hash of the mailbox either
        String hash = hasher.hash(EmailAddress.hashKey(TestPeople.emailOf(numbers.get(3))));
        assertThat(log.lines().filter(l -> l.contains("has used its share"))).singleElement().asString().doesNotContain(hash);
        // AC-14.1: only the keyed hash of a code is stored
        assertThat(requests).hasSize(4).allSatisfy(id -> assertThat(owner.queryForList("select code_hash from login_code where id = ?", String.class, id))
                .as("the stored code of request " + id).singleElement().satisfies(h -> assertThat(h.trim()).matches("[0-9a-f]{64}")));
    }
}
