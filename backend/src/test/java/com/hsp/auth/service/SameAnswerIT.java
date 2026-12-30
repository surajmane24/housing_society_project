package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * F-025 AC-4.1, 4.5, 4.8 (US-4, F-002 BR-7): the answer to a code request is the same for every kind (a) to (g). The resolve stage is
 * <b>held by a latch until every answer is back</b>, so nothing that depends on the number can have run before an answer. The mail limits are the real
 * counters in the database, only the sender is a stand-in.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {"hsp.auth.async-send=true", "hsp.auth.resolve-queue=12"})
class SameAnswerIT extends AbstractIntegrationTest {

    private static final int RESOLVE_QUEUE = 12;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final String DROP_TEXT = "login codes were not sent: the queue was full";

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired HmacHasher hasher;
    @Autowired LoginCodePlaces places;
    @MockitoSpyBean LoginCodeResolver resolver;
    final JdbcTemplate owner = OwnerJdbc.template();

    private volatile CountDownLatch gate = new CountDownLatch(1);
    private final AtomicInteger resolved = new AtomicInteger();
    /** The answers of every kind so far, made comparable; and the id of the code request of each. */
    private final Map<String, String> answers = new LinkedHashMap<>();
    private final Map<String, String> ids = new LinkedHashMap<>();
    private final Map<String, MobileNumber> numbers = new LinkedHashMap<>();
    private Society society;

    @BeforeEach
    void holdTheResolveStage() {
        owner.update("delete from mail_daily_count");
        society = login.society();
        doAnswer(call -> {
            gate.await();
            try {
                return call.callRealMethod();
            } finally {
                resolved.incrementAndGet();
            }
        }).when(resolver).resolve(any());
    }

    @AfterEach
    void clean() {
        gate.countDown();
        sender.reset();
        owner.update("delete from mail_daily_count");
    }

    private Member member(String kind, Society society, MemberStatus status) {
        MobileNumber m = TestLogin.randomMobile();
        numbers.put(kind, m);
        return login.member(society, m, "Asha Test", Set.of(Role.OWNER), status);
    }

    private void used(String mailClass, UUID scope, int sent) {
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, ?, ?, ?) on conflict (day, mail_class, scope_id)"
                + " do update set sent = excluded.sent", LocalDate.ofInstant(Instant.now(), INDIA), mailClass, scope, sent);
    }

    private void fullMailbox(String kind) {
        String hash = hasher.hash(EmailAddress.hashKey(TestPeople.emailOf(numbers.get(kind))));
        for (int i = 0; i < 10; i++) {
            assertThat(places.take(hash, society.getId(), true)).isEqualTo(LoginCodePlaces.Result.TAKEN);
        }
    }

    /** One request from its own network address, while the resolve stage is held. */
    private void ask(String kind) throws Exception {
        MobileNumber m = numbers.get(kind);
        int before = resolved.get();
        MockHttpServletResponse r = api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted()).andReturn().getResponse();
        assertThat(resolved.get()).as("nothing was resolved before the answer").isEqualTo(before);
        String id = JsonPath.read(r.getContentAsString(), "$.codeRequestId");
        ids.put(kind, id);
        answers.put(kind, comparable(r).replace(id, "ID").replace(m.masked(), "NUMBER"));
        assertThat(r.getContentAsString()).as("no part of an address").doesNotContain("@").doesNotContain("example");
    }

    /** Status, every header and the body; the request id is random. */
    private static String comparable(MockHttpServletResponse r) throws Exception {
        Map<String, Object> headers = new TreeMap<>();
        r.getHeaderNames().stream().filter(h -> !h.equalsIgnoreCase("X-Request-Id")).forEach(h -> headers.put(h, r.getHeaders(h)));
        return r.getStatus() + " " + headers + " " + r.getContentAsString();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 1500 && !condition.getAsBoolean(); i++) {
            Thread.sleep(10);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private boolean armed(String kind) {
        return owner.queryForObject("select deliverable or mail_hash is not null from login_code where id = ?::uuid", Boolean.class, ids.get(kind));
    }

    /** Lets the held requests through, waits for them, and holds the next ones again. */
    private void letThrough(int requests) throws InterruptedException {
        gate.countDown();
        await(() -> resolved.get() == requests);
        resolved.set(0);
        gate = new CountDownLatch(1);
    }

    private static List<String> applicationLines(CapturedOutput output, int from) {
        return output.getAll().substring(from).lines().filter(l -> !l.contains("com.hsp.common.web.RequestIdFilter"))
                .filter(l -> l.contains(" c.h.") || l.contains(" com.hsp.") || l.contains("WARN") || l.contains("ERROR")).toList();
    }

    @Test
    void everyKindGetsTheSameAnswerBeforeAnythingIsLookedUp(CapturedOutput output) throws Exception {
        numbers.put("a unknown", TestLogin.randomMobile());
        TestPeople.withoutAddress(owner, member("b no address", society, MemberStatus.ACTIVE).getPersonId());
        member("c registered", society, MemberStatus.ACTIVE);
        member("c invited", society, MemberStatus.INVITED);
        member("d deactivated", society, MemberStatus.DEACTIVATED);
        Member expired = member("d expired", society, MemberStatus.INVITED);
        owner.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", expired.getId());
        Member cancelled = member("d cancelled", society, MemberStatus.INVITED);
        owner.update("update society_member set deleted_at = now(), deleted_by = 't' where id = ?", cancelled.getId());
        owner.update("update person set deleted_at = now(), deleted_by = 't' where id = ?", cancelled.getPersonId());
        member("f mailbox limit", society, MemberStatus.ACTIVE);
        fullMailbox("f mailbox limit");
        Society greedy = login.society();
        member("f society share", greedy, MemberStatus.ACTIVE);
        used("LOGIN", greedy.getId(), 200_000);

        // 1. no log line of any kind tells them apart: only the line of the used-up share, which names a society
        int start = output.getAll().length();
        List<String> first = List.copyOf(numbers.keySet());
        for (String kind : first) {
            ask(kind);
        }
        letThrough(first.size());
        await(() -> sender.count(numbers.get("c registered")) == 1 && sender.count(numbers.get("c invited")) == 1);
        assertThat(applicationLines(output, start)).singleElement().asString().contains("The society " + greedy.getId() + " has used its share");

        assertThat(output.getAll().substring(start).lines().filter(l -> l.contains("RequestIdFilter")).map(l -> l.replaceAll(".*request completed|durationMs=.*", "")).distinct())
                .as("the line of the request is the same for every kind").hasSize(1);

        // 2. (e) the mail server refuses
        member("e not sent", society, MemberStatus.ACTIVE);
        sender.failWith(new IllegalStateException("mail server"));
        ask("e not sent");
        letThrough(1);
        await(() -> output.getAll().contains("A login code could not be sent (IllegalStateException)"));
        sender.reset();

        // 3. (f) the class of the installation is used up; and all three limits at once
        member("f class limit", society, MemberStatus.ACTIVE);
        member("f all limits", greedy, MemberStatus.ACTIVE);
        fullMailbox("f all limits");
        used("LOGIN", new UUID(0, 0), 200_000);
        ask("f class limit");
        ask("f all limits");
        letThrough(2);

        // 4. (g) the queue is full: two requests are being resolved, twelve wait, the next ones are dropped
        for (int i = 0; i < LoginCodeDispatcher.RESOLVE_THREADS + RESOLVE_QUEUE; i++) {
            numbers.put("filler " + i, TestLogin.randomMobile());
            ask("filler " + i);
        }
        used("LOGIN", new UUID(0, 0), 0);
        member("g queue full", society, MemberStatus.ACTIVE);
        assertThat(output.getAll()).doesNotContain(DROP_TEXT);
        ask("g queue full");
        assertThat(output.getAll()).contains(" 1 " + DROP_TEXT);
        letThrough(LoginCodeDispatcher.RESOLVE_THREADS + RESOLVE_QUEUE);

        // the answers
        assertThat(answers).hasSize(first.size() + 1 + 2 + LoginCodeDispatcher.RESOLVE_THREADS + RESOLVE_QUEUE + 1);
        String reference = answers.get("c registered");
        assertThat(reference).startsWith("202 ").contains("\"codeRequestId\":\"ID\"").contains("\"maskedMobile\":\"NUMBER\"");
        answers.forEach((kind, answer) -> assertThat(answer).as(kind).isEqualTo(reference));

        // what happened behind them
        for (String kind : numbers.keySet()) {
            boolean mailed = kind.startsWith("c ");
            assertThat(sender.count(numbers.get(kind))).as(kind).isEqualTo(mailed ? 1 : 0);
            assertThat(armed(kind)).as(kind).isEqualTo(mailed || kind.startsWith("e "));
        }

        // AC-4.5: a wrong code is answered the same for all of them, with tries left
        Map<String, String> wrong = new LinkedHashMap<>();
        for (String kind : numbers.keySet()) {
            if (kind.startsWith("filler")) {
                continue;
            }
            String code = sender.lastCode(numbers.get(kind)).orElse("").equals("111111") ? "222222" : "111111";
            var r = api.loginWithId(ids.get(kind), numbers.get(kind), code, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest()).andReturn().getResponse();
            wrong.put(kind, comparable(r).replaceAll("\"requestId\":\"[^\"]*\"", "RID"));
        }
        assertThat(wrong.get("c registered")).contains("OTP_INCORRECT").contains("\"triesLeft\":4");
        wrong.forEach((kind, answer) -> assertThat(answer).as(kind).isEqualTo(wrong.get("c registered")));

        // AC-4.8, 14.2: no line names a number, an address or a code
        String log = output.getAll().substring(start);
        for (MobileNumber m : numbers.values()) {
            assertThat(log).doesNotContain(m.e164().substring(3)).doesNotContain(m.masked());
            sender.lastCode(m).ifPresent(code -> assertThat(log).doesNotContain(code));
        }
    }

    // ---- B-089, B-090, B-095 (AC-B089.6): marks and an open pass tell nothing either

    /** What one request gave: the comparable answer, the seconds to wait, and every SQL statement that ran before the answer, in its order. */
    private record Given(int status, String answer, long seconds, List<String> statements) {}

    /** The statements of the request thread: the same texts in the same order mean the same work, whatever is found. */
    private Given request(MobileNumber m, String address, AuthApi.Device device) throws Exception {
        gate.countDown(); // not held here, and waited for below: nothing of this test is left in the queue for the next one
        int before = resolved.get();
        Logger jdbc = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        Level level = jdbc.getLevel();
        ListAppender<ILoggingEvent> lines = new ListAppender<>();
        lines.setContext(jdbc.getLoggerContext());
        lines.start();
        jdbc.addAppender(lines);
        jdbc.setLevel(Level.DEBUG);
        MockHttpServletResponse r;
        try {
            r = api.requestCode(m.e164(), address, device).andReturn().getResponse();
        } finally {
            jdbc.setLevel(level);
            jdbc.detachAppender(lines);
        }
        if (r.getStatus() == 202) {
            await(() -> resolved.get() == before + 1);
        }
        String here = Thread.currentThread().getName();
        List<String> statements = List.copyOf(lines.list).stream().filter(l -> l.getThreadName().equals(here)).map(ILoggingEvent::getFormattedMessage)
                .filter(l -> l.contains("Executing prepared SQL statement [")).map(l -> l.replaceAll("(?s)^.*?\\[(.*)]$", "$1")).toList();
        String body = r.getContentAsString();
        java.util.regex.Matcher wait = java.util.regex.Pattern.compile("\"retryAfterSeconds\":(\\d+)").matcher(body);
        String answer = comparable(r).replaceAll("\"(codeRequestId|requestId)\":\"[^\"]*\"", "ID").replaceAll("\"retryAfterSeconds\":\\d+", "WAIT")
                .replaceAll("Retry-After=\\[\\d+]", "WAIT").replace(m.masked(), "NUMBER");
        return new Given(r.getStatus(), answer, wait.find() ? Long.parseLong(wait.group(1)) : 0, statements);
    }

    private String mark(MobileNumber number, Member member) {
        String mark = UUID.randomUUID().toString().replace("-", "") + "Mark_of_him";
        owner.update("insert into known_device (id, mark_hash, mobile_hash, person_id, client, created_at, last_login_at) values (?, ?, ?, ?, 'WEB', now(), now())", UUID.randomUUID(),
                hasher.hash("device:" + mark), hasher.mobileHash(number), member.getPersonId());
        return mark;
    }

    private void open(MobileNumber number, Member member, String address) {
        owner.update("insert into operator_pass (id, mobile_hash, address_hash, person_id, created_at, expires_at) values (?, ?, ?, ?, now(), now() + interval '30 minutes')", UUID.randomUUID(),
                hasher.mobileHash(number), hasher.networkHash(address), member.getPersonId());
    }

    /**
     * AC-B089.6 without a clock: a registered and an unknown number get the same answer after the same statements, with no mark, with marks that are not
     * theirs, with a damaged text, with their own mark among five, with a pass for the asking address and with one for another address; before the limits
     * and when they are used up. At the limits only the own mark and the own address get a code, and that answer is the one everybody gets before the limits.
     */
    @Test
    void theAnswerAndTheStatementsDoNotDependOnNumberMarkOrPass() throws Exception {
        MobileNumber other = TestLogin.randomMobile();
        Member otherMember = login.member(society, other, "Other Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        List<String> ofOthers = java.util.stream.Stream.generate(() -> mark(other, otherMember)).limit(5).toList();
        for (boolean usedUp : List.of(false, true)) {
            Map<String, Given> asBefore = new LinkedHashMap<>();
            Map<String, Given> known = new LinkedHashMap<>();
            for (boolean registered : List.of(true, false)) {
                for (String how : List.of("nothing", "one foreign mark", "five foreign marks", "damaged", "pass for another address", "own mark among five", "pass for this address")) {
                    if (!registered && (how.startsWith("pass") || how.startsWith("own"))) {
                        continue; // nobody can make one: a mark comes with a login, a pass with the command for a registered number
                    }
                    MobileNumber number = TestLogin.randomMobile();
                    Member member = registered ? login.member(society, number, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE) : null;
                    String address = TestLogin.randomAddress();
                    if (how.startsWith("pass")) {
                        open(number, member, how.endsWith("this address") ? address : TestLogin.randomAddress());
                    }
                    AuthApi.Device device = AuthApi.Device.web(switch (how) {
                        case "one foreign mark" -> ofOthers.getFirst();
                        case "five foreign marks" -> String.join(".", ofOthers);
                        case "damaged" -> ofOthers.getFirst() + ".x";
                        case "own mark among five" -> String.join(".", ofOthers.subList(0, 4)) + "." + mark(number, member);
                        default -> null;
                    });
                    for (int i = 0; usedUp && i < 10; i++) {
                        owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at)"
                                + " values (?, ?, ?, ?, false, 0, now() - interval '70 minutes', now() - interval '60 minutes')", UUID.randomUUID(), hasher.mobileHash(number),
                                hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x" + UUID.randomUUID()));
                    }
                    Given given = request(number, address, device);
                    (how.startsWith("own") || how.endsWith("this address") ? known : asBefore).put((registered ? "registered, " : "unknown, ") + how, given);
                }
            }
            assertThat(asBefore).hasSize(9);
            assertThat(known).hasSize(2);
            Given reference = asBefore.get("unknown, nothing");
            assertThat(reference.status()).isEqualTo(usedUp ? 429 : 202);
            assertThat(reference.statements()).as("both look-ups run").filteredOn(q -> q.contains("known_device")).singleElement().asString().contains("(?, ?, ?, ?, ?)");
            assertThat(reference.statements()).filteredOn(q -> q.contains("operator_pass")).hasSize(1);
            asBefore.forEach((name, given) -> {
                assertThat(given.answer()).as(name).isEqualTo(reference.answer());
                assertThat(given.statements()).as(name).isEqualTo(reference.statements());
                assertThat(given.seconds()).as(name).isBetween(reference.seconds() - 5, reference.seconds() + 5);
            });
            Given accepted = usedUp ? request(TestLogin.randomMobile(), TestLogin.randomAddress(), AuthApi.Device.web(null)) : reference;
            known.forEach((name, given) -> {
                assertThat(given.status()).as(name).isEqualTo(202);
                assertThat(given.answer()).as(name).isEqualTo(accepted.answer());
                assertThat(given.statements()).as(name).isEqualTo(accepted.statements());
            });
        }
    }

    /** While a pass is open, and after its person used the reserve, a stranger who asks from elsewhere reads the refusal he read before, with the same time. */
    @Test
    void aStrangerDoesNotNoticeThatANumberWasOpened() throws Exception {
        MobileNumber number = TestLogin.randomMobile();
        Member member = login.member(society, number, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        MobileNumber unknown = TestLogin.randomMobile();
        for (MobileNumber m : List.of(number, unknown)) {
            for (int i = 0; i < 10; i++) {
                owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at)"
                        + " values (?, ?, ?, ?, false, 0, now() - interval '70 minutes', now() - interval '60 minutes')", UUID.randomUUID(), hasher.mobileHash(m),
                        hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x" + UUID.randomUUID()));
            }
        }
        String home = TestLogin.randomAddress();
        AuthApi.Device none = AuthApi.Device.UNKNOWN;
        Given before = request(number, TestLogin.randomAddress(), none);
        open(number, member, home);
        Given open = request(number, TestLogin.randomAddress(), none);
        assertThat(request(number, home, none).status()).isEqualTo(202);
        Given used = request(number, TestLogin.randomAddress(), none);
        Given ofUnknown = request(unknown, TestLogin.randomAddress(), none);
        for (Given given : List.of(open, used, ofUnknown)) {
            assertThat(given.answer()).isEqualTo(before.answer());
            assertThat(given.statements()).isEqualTo(before.statements());
            assertThat(given.seconds()).isBetween(before.seconds() - 5, before.seconds());
        }
    }

    /** General codes of a number, each asked from an address of its own, unless one is given. */
    private void generalCodes(MobileNumber number, String address, int codes, String ago) {
        for (int i = 0; i < codes; i++) {
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at)"
                    + " values (?, ?, ?, ?, false, 0, now() - ?::interval, now() - ?::interval)", UUID.randomUUID(), hasher.mobileHash(number),
                    hasher.networkHash(address == null ? TestLogin.randomAddress() : address), hasher.hash("x" + UUID.randomUUID()), ago, ago);
        }
    }

    /**
     * AC-B111.1: a known request has just got a code from the reserve. Whoever asks for the same number from elsewhere within the next 60 seconds gets the
     * answer he gets for a number nobody has with the same general codes, after the same statements: in all three states of the general codes.
     */
    @ParameterizedTest
    @ValueSource(strings = {"used up", "one comes free in this minute", "not used up"})
    void aCodeFromTheReserveDoesNotDelayAStranger(String generalCodes) throws Exception {
        MobileNumber number = TestLogin.randomMobile();
        Member member = login.member(society, number, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        MobileNumber unknown = TestLogin.randomMobile();
        String home = TestLogin.randomAddress();
        for (MobileNumber m : List.of(number, unknown)) {
            switch (generalCodes) {
                case "used up" -> generalCodes(m, null, 10, "70 minutes");
                case "one comes free in this minute" -> {
                    generalCodes(m, null, 1, "3570 seconds");
                    generalCodes(m, null, 4, "20 minutes");
                }
                default -> generalCodes(m, home, 3, "20 minutes"); // only the share of the own address is used up
            }
        }
        assertThat(request(number, home, AuthApi.Device.web(mark(number, member))).status()).isEqualTo(202);
        assertThat(owner.queryForObject("select count(*) from login_code where mobile_hash = ? and reserve", Integer.class, hasher.mobileHash(number))).isEqualTo(1);

        Given ofRegistered = request(number, TestLogin.randomAddress(), AuthApi.Device.UNKNOWN);
        Given ofUnknown = request(unknown, TestLogin.randomAddress(), AuthApi.Device.UNKNOWN);
        assertThat(ofUnknown.status()).isEqualTo(generalCodes.equals("not used up") ? 202 : 429);
        assertThat(ofRegistered.answer()).isEqualTo(ofUnknown.answer());
        assertThat(ofRegistered.seconds()).isBetween(ofUnknown.seconds() - 5, ofUnknown.seconds() + 5);
        assertThat(ofRegistered.statements()).isEqualTo(ofUnknown.statements());
    }
}
