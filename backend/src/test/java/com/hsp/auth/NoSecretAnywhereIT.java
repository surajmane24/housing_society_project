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
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.RecordingSender;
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
import org.hibernate.resource.jdbc.internal.ResourceRegistryStandardImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * F-025 AC-14.1 to 14.5, 4.8, design 7.2. Logins and both ways to change an address over a real HTTP connection with every logger
 * at the level TRACE; then the codes, the addresses, the numbers and the hash of the address are searched in every log line, in every answer, and in
 * every text column of the tables that could keep one. B-093: also an invite, and also what Hibernate writes only when a server starts at TRACE.
 */
@ExtendWith(OutputCaptureExtension.class)
class NoSecretAnywhereIT extends AbstractIntegrationTest {

    private static final List<String> TABLES = List.of("audit_log", "notification", "inbox_item", "delivery", "delivery_attempt", "notification_request", "login_code",
            "email_confirmation", "known_device", "operator_pass",
            "device_registration");

    @LocalServerPort int port;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired HmacHasher hasher;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender mails;
    @Autowired NotificationTestSupport nts;
    @Autowired com.hsp.notification.api.DeviceTokenKeys tokenKeys;
    @org.springframework.beans.factory.annotation.Value("${hsp.data-key.value}") String dataKey;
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

    private String call(String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", "application/json");
        if (headers.length > 0) {
            request.headers(headers);
        }
        HttpResponse<String> r = http.send(request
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
        for (Society s : List.of(society, society, society, greedy, society)) {
            people.add(login.member(s, TestLogin.randomMobile(), "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE));
        }
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'LOGIN', ?, 200000)", LocalDate.ofInstant(Instant.now(), ZoneId.of("Asia/Kolkata")),
                greedy.getId());
        List<MobileNumber> numbers = people.stream().map(p -> p.getPerson().getMobile()).toList();
        List<String> codes = new ArrayList<>();
        String webMark;
        String phoneMark;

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
            // the mark of the device (AC-12.3): one in the cookie of the browser, one in the answer to the phone; both are sent back once
            webMark = java.util.regex.Pattern.compile("hsp_device=([^;]+);").matcher(answers.removeLast()).results().findFirst().orElseThrow().group(1);
            String phoneId = ask(numbers.get(4));
            phoneMark = JsonPath.read(call("/api/v1/auth/login", "{\"codeRequestId\":\"" + phoneId + "\",\"mobile\":\"" + numbers.get(4).e164() + "\",\"code\":\""
                    + sender.lastCode(numbers.get(4)).orElseThrow() + "\",\"client\":\"MOBILE\"}"), "$.deviceMark");
            answers.removeLast();
            call("/api/v1/auth/otp", "{\"mobile\":\"" + numbers.get(0).e164() + "\"}", "Origin", "http://localhost:3000", "Cookie", "hsp_device=" + webMark);
            call("/api/v1/auth/otp", "{\"mobile\":\"" + numbers.get(4).e164() + "\",\"deviceMark\":\"" + phoneMark + "\"}");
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
        secrets.put("mark web", webMark);
        secrets.put("mark phone", phoneMark);
        assertThat(leaks(log, secrets)).isEmpty();

        // the line of a used-up share holds no hash of the mailbox either
        String hash = hasher.hash(EmailAddress.hashKey(TestPeople.emailOf(numbers.get(3))));
        assertThat(log.lines().filter(l -> l.contains("has used its share"))).singleElement().asString().doesNotContain(hash);
        // AC-14.1: only the keyed hash of a code is stored
        assertThat(requests).hasSize(5).allSatisfy(id -> assertThat(owner.queryForList("select code_hash from login_code where id = ?", String.class, id))
                .as("the stored code of request " + id).singleElement().satisfies(h -> assertThat(h.trim()).matches("[0-9a-f]{64}")));
    }

    /** Where a secret was found: in the log, in an answer of the API or in a table. */
    private Map<String, List<String>> leaks(String log, Map<String, String> secrets) {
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
        return found;
    }

    /** B-093, AC-B093.1: an invite with its mail and its push, by a Society Admin; masked forms are allowed, whole numbers and addresses are not. */
    @Test
    void noAddressAndNoNumberIsLeftBehindByAnInvite(CapturedOutput output) throws Exception {
        assertThat(ReflectionTestUtils.getField(ResourceRegistryStandardImpl.class, "IS_TRACE_ENABLED")).as("Hibernate writes what it writes on a server that starts at TRACE (TestDatabase)")
                .isEqualTo(true);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber invited = TestLogin.randomMobile();
        Map<String, String> secrets = new LinkedHashMap<>();
        for (MobileNumber m : List.of(admin.person().getMobile(), invited)) {
            secrets.put("address " + secrets.size(), TestPeople.emailOf(m));
            secrets.put("number " + secrets.size(), m.e164().substring(3));
        }
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        try {
            assertThat(request("POST", "people", admin, "{\"name\":\"New Person\",\"email\":\"" + TestPeople.emailOf(invited) + "\",\"mobile\":\"" + invited.e164()
                    + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")).startsWith("201");
            ask(invited);
            assertThat(sender.lastCode(invited)).isPresent();
        } finally {
            root.setLevel(before);
        }
        String log = output.getAll().substring(start);
        assertThat(log).as("the log was really at TRACE").contains("TRACE").contains("/api/v1/people");
        assertThat(leaks(log, secrets)).isEmpty();
    }

    /** B-044, AC-B044.4: a phone registers, a row from before the encryption is encrypted, and the phone logs out. */
    @Test
    void noPushTokenIsLeftBehind(CapturedOutput output) throws Exception {
        Member m = login.active(Set.of(Role.OWNER)).member();
        LoggedIn phone = login.login(m, "MOBILE");
        LoggedIn old = login.login(m, "MOBILE");
        Map<String, String> secrets = new LinkedHashMap<>();
        secrets.put("token new", "tokenNew" + UUID.randomUUID().toString().replace("-", ""));
        secrets.put("token old", "tokenOld" + UUID.randomUUID().toString().replace("-", ""));
        secrets.put("key", dataKey);
        owner.update("insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, app_language, created_at,"
                + " last_seen_at) values (?, ?, ?, ?, ?, 'ANDROID', 'FCM', ?, ?, 'en', now(), now())", UUID.randomUUID(), m.getSocietyId(), m.getId(), old.sessionId(), UUID.randomUUID(),
                secrets.get("token old"), hasher.hash("push-token|" + secrets.get("token old")));
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        String body = "{\"platform\":\"ANDROID\",\"pushToken\":\"" + secrets.get("token new") + "\",\"appLanguage\":\"en\"}";
        try {
            answers.add(request("PUT", "me/devices/" + UUID.randomUUID(), phone, body));
            answers.add(request("PUT", "me/devices/" + UUID.randomUUID(), phone, body.replace("ANDROID", "WINDOWS"))); // refused
            assertThat(answers).element(answers.size() - 2).asString().startsWith("204");
            assertThat(answers.getLast()).startsWith("400");
            assertThat(tokenKeys.renew().changed()).isGreaterThanOrEqualTo(1);
            assertThat(owner.queryForObject("select count(*) from device_registration where member_id = ? and push_token_cipher is not null", Integer.class, m.getId())).isEqualTo(2);
            assertThat(leaks(output.getAll().substring(start), secrets)).isEmpty();
            answers.add(request("POST", "auth/logout", phone, "{}"));
        } finally {
            root.setLevel(before);
        }
        String log = output.getAll().substring(start);
        assertThat(log).as("the log was really at TRACE").contains("TRACE").contains("/api/v1/me/devices");
        assertThat(leaks(log, secrets)).isEmpty();
    }

    private String request(String method, String path, LoggedIn in, String body) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/" + path)).header("Content-Type", "application/json")
                .header("Authorization", in.bearer()).method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        return r.statusCode() + " " + r.body();
    }

    /** Only the person himself and a Society Admin may read an address, and only as part of the profile; so these answers are searched, the profile is not. */
    private void step(LoggedIn in, String path, String body, String expected) throws Exception {
        String answer = request("POST", "me/login-email/change" + path, in, body);
        assertThat(answer).startsWith(expected);
        answers.add(answer);
    }

    private String mailedCode() {
        return java.util.regex.Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(mails.calls().getLast().body()).results().findFirst().orElseThrow().group();
    }

    /**
     * Slice D: the own change with a wrong code, a refused address and a mail that fails, then a change by the Society Admin. B-091: his message to the former
     * mailbox waits for the next day; {@code held_mail} is the one table that keeps an address meanwhile, and nothing of it is in a log.
     */
    @Test
    void noCodeNoAddressAndNoNumberIsLeftBehindByAChange(CapturedOutput output) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn me = login.login(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        String digits = me.person().getMobile().e164().substring(3);
        String first = "first." + digits + "@example.in";
        String failed = "failed." + digits + "@example.in";
        String second = "second." + digits + "@example.in";
        Map<String, String> secrets = new LinkedHashMap<>();
        for (LoggedIn in : List.of(admin, me)) {
            secrets.put("address " + secrets.size(), TestPeople.emailOf(in.person().getMobile()));
            secrets.put("number " + secrets.size(), in.person().getMobile().e164().substring(3));
        }
        List.of(first, failed, second).forEach(a -> secrets.put("address " + secrets.size(), a));

        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        try {
            step(me, "", "", "200");
            String current = mailedCode();
            secrets.put("code " + secrets.size(), current);
            step(me, "/current-code", "{\"code\":\"" + (current.equals("918273") ? "918274" : "918273") + "\"}", "400");
            step(me, "/current-code", "{\"code\":\"" + current + "\"}", "200");
            step(me, "/new-address", "{\"email\":\"" + TestPeople.emailOf(me.person().getMobile()) + "\"}", "409");
            mails.failWith(new IllegalStateException("550 " + failed + " refused, code " + current));
            answers.add(request("POST", "me/login-email/change/new-address", me, "{\"email\":\"" + failed + "\"}"));
            mails.reset();
            step(me, "/new-address", "{\"email\":\"" + first + "\"}", "200");
            String fresh = mailedCode();
            secrets.put("code " + secrets.size(), fresh);
            step(me, "/new-code", "{\"email\":\"" + failed + "\",\"code\":\"" + fresh + "\"}", "40");
            assertThat(request("POST", "me/login-email/change/new-code", me, "{\"email\":\"" + first + "\",\"code\":\"" + fresh + "\"}")).startsWith("200").contains(first);
            // B-113: the place is asked for by the change; it was the sender who found none
            owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'CHANGED', ?, 1000) on conflict (day, mail_class, scope_id) do update set sent = 1000",
                    com.hsp.common.time.BusinessTime.today(java.time.Clock.systemUTC()), admin.society().getId());
            Long version = owner.queryForObject("select version from society_member where id = ?", Long.class, me.member().getId());
            assertThat(request("PUT", "people/" + me.member().getId() + "/login-email", admin, "{\"email\":\"" + second + "\",\"version\":" + version
                    + ",\"confirmed\":true}")).startsWith("200").contains(second);
            assertThat(owner.queryForList("select to_address from held_mail where society_id = ?", String.class, admin.society().getId())).containsExactly(first);
            owner.update("update delivery set next_attempt_at = now() - interval '1 minute' where id in (select delivery_id from held_mail where society_id = ?)", admin.society().getId());
            nts.sendOnly(admin.society().getId());
            assertThat(mails.calls().getLast().addressOverride().value()).isEqualTo(first);
            assertThat(owner.queryForObject("select count(*) from held_mail where society_id = ?", Integer.class, admin.society().getId())).isZero();
        } finally {
            root.setLevel(before);
            mails.reset();
        }
        String log = output.getAll().substring(start);
        assertThat(log).as("the log was really at TRACE").contains("TRACE").contains("/login-email");
        assertThat(leaks(log, secrets)).isEmpty();
        // AC-14.6: the audit rows have the hashes, so two of them can be compared without an address
        assertThat(owner.queryForList("select detail ->> 'newHash' from audit_log where target_id = ? and action = 'EMAIL_CHANGED' order by occurred_at", String.class,
                me.member().getId())).containsExactly(hasher.hash(EmailAddress.hashKey(first)), hasher.hash(EmailAddress.hashKey(second)));
    }
}
