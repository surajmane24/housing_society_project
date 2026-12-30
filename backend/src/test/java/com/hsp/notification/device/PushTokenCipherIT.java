package com.hsp.notification.device;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.DataCipher;
import com.hsp.common.security.DataKeys;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.tenancy.StartRefusedException;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.DeviceTokens;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeviceTokenKeys.Result;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.people.entity.Member;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-044 (AC-B044.1, .2; design 5.7): the push tokens in the database are encrypted. Rows from before V40 keep working and are encrypted by the application; the key can
 * be changed; a stop in the middle, a wrong key and a missing key lose no token.
 */
@PushTest
@ExtendWith(OutputCaptureExtension.class)
class PushTokenCipherIT extends AbstractIntegrationTest {

    /** The number of the key of the test profile. */
    private static final int TEST_NUMBER = 1;
    private static final String NEW_KEY = Base64.getEncoder().encodeToString("a-new-data-key-of-tests-01234567".getBytes(StandardCharsets.UTF_8));

    /** The key of the test profile. */
    @Value("${hsp.data-key.value}") String testKey;
    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired PlatformTransactionManager transactions;
    @Autowired MutableClock clock;
    @Autowired RecordingPushSender phones;
    @Autowired DeviceTokens tokens;
    @Autowired JdbcClient jdbc;
    @Autowired JdbcTemplate app;
    @Autowired AdvisoryLock locks;
    @Autowired AuditLog audit;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        owner.update("delete from device_registration"); // the step looks at all societies, so also at rows that other classes left
        phones.reset();
        PushTest.Clock.at(clock, java.time.LocalTime.NOON);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    // ---- helpers ----

    private static DataCipher cipher(String key, int number, String old) {
        return new DataCipher(DataKeys.of(key, String.valueOf(number), old));
    }

    /** The step of a server with these keys. */
    private PushTokenEncryption server(DataCipher cipher) {
        return new PushTokenEncryption(new DeviceStore(jdbc, cipher), cipher, locks, audit, transactions, new MockEnvironment(), true);
    }

    private PushTokenEncryption server(String key, int number, String old) {
        return server(cipher(key, number, old));
    }

    private LoggedIn register(Member m, UUID installation, String token) throws Exception {
        LoggedIn phone = login.login(m, "MOBILE");
        mvc.perform(put("/api/v1/me/devices/" + installation).header("Authorization", phone.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        return phone;
    }

    private static String token() {
        return "tok-" + UUID.randomUUID();
    }

    /** A row as a version before V40 wrote it. */
    private LoggedIn oldRow(Member m, String token) {
        LoggedIn phone = login.login(m, "MOBILE");
        owner.update("insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, app_language, created_at,"
                + " last_seen_at) values (?, ?, ?, ?, ?, 'ANDROID', 'FCM', ?, ?, 'en', now(), now())", UUID.randomUUID(), m.getSocietyId(), m.getId(), phone.sessionId(), UUID.randomUUID(),
                token, tokens.hash(token));
        return phone;
    }

    private Member resident() {
        return login.active(Set.of(Role.OWNER)).member();
    }

    private List<Map<String, Object>> rows() {
        return owner.queryForList("select * from device_registration order by id");
    }

    private long plain() {
        return rows().stream().filter(r -> r.get("push_token") != null).count();
    }

    private void push(Member m) {
        SocietyContext.runAs(m.getSocietyId(), () -> tx.execute(s -> notifications.request(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION).key("test:" + UUID.randomUUID())
                .recipients(RecipientRule.persons(m.getId())).build())));
        nts.process(m.getSocietyId());
    }

    // ---- tests ----

    /** AC-B044.1: whoever reads the whole table, as its owner or as the application without the key, finds no token; equal tokens do not look equal. */
    @Test
    void theDatabaseHoldsNoToken() throws Exception {
        Member m = resident();
        UUID installation = UUID.randomUUID();
        String token = token();
        register(m, installation, token);
        Map<String, Object> first = rows().getFirst();
        assertThat(first).containsEntry("push_token", null).containsEntry("push_token_key", TEST_NUMBER);
        for (String text : List.of(token, Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8)), java.util.HexFormat.of().formatHex(token.getBytes(StandardCharsets.UTF_8)))) {
            assertThat(owner.queryForObject("select count(*) from device_registration d where d::text ilike ?", Integer.class, "%" + text + "%")).isZero();
            assertThat(SocietyContext.runAs(m.getSocietyId(), () -> tx.<Integer>execute(s -> app.queryForObject("select count(*) from device_registration d where d::text ilike ?", Integer.class,
                    "%" + text + "%")))).isZero();
        }
        assertThat(tokens.read(first)).isEqualTo(token);
        // the same phone with the same token: the row and its id stay, the bytes are others
        register(m, installation, token);
        Map<String, Object> second = rows().getFirst();
        assertThat(rows()).hasSize(1);
        assertThat(second.get("id")).isEqualTo(first.get("id"));
        assertThat((byte[]) second.get("push_token_cipher")).isNotEqualTo(first.get("push_token_cipher"));
        assertThat(tokens.read(second)).isEqualTo(token);
    }

    /** AC-B044.2: a phone from before the change gets its push before the step and after it, without a new login. */
    @Test
    void aPhoneFromBeforeTheChangeStillGetsItsPush() {
        Member m = resident();
        String token = token();
        oldRow(m, token);
        push(m);
        assertThat(phones.sentTo(m.getId())).as("before the step").hasSize(1);

        assertThat(server(testKey, TEST_NUMBER, "").encryptOldRows()).isEqualTo(1);
        assertThat(rows()).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("push_token", null).containsEntry("push_token_hash", tokens.hash(token));
            assertThat(tokens.read(r)).isEqualTo(token);
        });
        push(m);
        assertThat(phones.sentTo(m.getId())).as("after the step").hasSize(2);
        assertThat(server(testKey, TEST_NUMBER, "").encryptOldRows()).as("nothing left to do").isZero();
    }

    /** The look-up of a stored token, before and after the step: the same phone again, in another society, and the logout. */
    @Test
    void aRowFromBeforeIsFoundAgain() throws Exception {
        Member a = resident();
        Member b = resident();
        for (boolean encrypted : new boolean[] {false, true}) {
            String token = token();
            oldRow(a, token);
            if (encrypted) {
                server(testKey, TEST_NUMBER, "").encryptOldRows();
            }
            UUID installation = UUID.randomUUID();
            register(a, installation, token);
            assertThat(rows()).as("the app was installed again: one row").singleElement().satisfies(r -> assertThat(r).containsEntry("installation_id", installation));

            LoggedIn phone = register(b, UUID.randomUUID(), token);
            assertThat(rows()).as("the phone moved to another society").singleElement().satisfies(r -> assertThat(r).containsEntry("society_id", b.getSocietyId()));
            mvc.perform(post("/api/v1/auth/logout").header("Authorization", phone.bearer())).andExpect(status().isNoContent());
            assertThat(rows()).isEmpty();
        }
        // a phone from before that registers again on the same installation: its readable token goes at once
        String token = token();
        oldRow(a, token);
        UUID same = (UUID) rows().getFirst().get("installation_id");
        register(a, same, token);
        assertThat(rows()).singleElement().satisfies(r -> assertThat(r).containsEntry("push_token", null));
        assertThat(tokens.read(rows().getFirst())).isEqualTo(token);
    }

    /** A stop in the middle: finished chunks stay, the open one is as before, every token is still there, and the next run ends the work. */
    @Test
    void aStopInTheMiddleLosesNothing() {
        Member m = resident();
        LoggedIn phone = oldRow(m, token());
        String many = "insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, app_language, created_at, last_seen_at)"
                + " select gen_random_uuid(), ?, ?, ?, gen_random_uuid(), 'ANDROID', 'FCM', 'token-number-' || lpad(n::text, 5, '0'), lpad(n::text, 64, '0'), 'en', now(), now() from generate_series(1, 249) n";
        owner.update(many, m.getSocietyId(), m.getId(), phone.sessionId());
        class Stopped extends DataCipher {
            private final AtomicInteger left = new AtomicInteger(230);

            Stopped(DataKeys keys) {
                super(keys);
            }

            @Override
            public Sealed seal(String place, UUID row, String text) {
                if (left.decrementAndGet() < 0) {
                    throw new IllegalStateException("the server stopped");
                }
                return super.seal(place, row, text);
            }
        }
        assertThatThrownBy(() -> server(new Stopped(DataKeys.of(testKey, "1", ""))).encryptOldRows()).hasMessage("the server stopped");
        assertThat(plain()).as("one chunk of 200 is done").isEqualTo(50);
        assertThat(rows()).allSatisfy(r -> assertThat(r.get("push_token") != null ? r.get("push_token") : tokens.read(r)).asString().startsWith("tok"));
        assertThat(server(testKey, TEST_NUMBER, "").encryptOldRows()).isEqualTo(50);
        assertThat(plain()).isZero();

        // the same for the change of the key
        DataKeys both = DataKeys.of(NEW_KEY, "7", "1:" + testKey);
        assertThatThrownBy(() -> server(new Stopped(both)).renew()).hasMessage("the server stopped");
        assertThat(rows().stream().filter(r -> r.get("push_token_key").equals(7)).count()).isEqualTo(200);
        assertThat(rows()).as("a server with both keys reads every row").allSatisfy(r -> assertThat(DeviceTokens.read(new DataCipher(both), r)).startsWith("tok"));
        assertThat(server(new DataCipher(both)).renew()).isEqualTo(new Result(50, 0, 0, 0));
        assertThat(rows()).allSatisfy(r -> assertThat(DeviceTokens.read(cipher(NEW_KEY, 7, ""), r)).startsWith("tok"));
        assertThat(rows().stream().map(r -> DeviceTokens.read(cipher(NEW_KEY, 7, ""), r)).distinct()).hasSize(250);
    }

    /** Two servers start at the same moment: every row is encrypted once. */
    @Test
    void twoServersAtOnce() {
        for (int i = 0; i < 12; i++) {
            oldRow(resident(), token());
        }
        var one = CompletableFuture.supplyAsync(() -> server(testKey, TEST_NUMBER, "").encryptOldRows());
        var two = CompletableFuture.supplyAsync(() -> server(testKey, TEST_NUMBER, "").encryptOldRows());
        int done = one.join() + two.join();
        done += server(testKey, TEST_NUMBER, "").encryptOldRows(); // what a server passed over because of the other one
        assertThat(done).isEqualTo(12);
        assertThat(plain()).isZero();
        assertThat(rows()).allSatisfy(r -> assertThat(tokens.read(r)).startsWith("tok-"));
    }

    /** A wrong key under the number of the stored tokens stops the start and changes nothing, also when a readable row is waiting. */
    @Test
    void aWrongKeyStopsTheStart() throws Exception {
        register(resident(), UUID.randomUUID(), token());
        oldRow(resident(), token());
        String before = owner.queryForObject("select md5(string_agg(d::text, '|' order by id)) from device_registration d", String.class);
        assertThatThrownBy(() -> server(NEW_KEY, TEST_NUMBER, "").afterSingletonsInstantiated()).isInstanceOf(StartRefusedException.class).message()
                .startsWith("The server does not start: the data key number 1 ").contains("Nothing was changed").contains("HSP_DATA_KEY_ID").doesNotContain(NEW_KEY).doesNotContain(testKey);
        // the same for a former key that is not the one it should be
        assertThatThrownBy(() -> server(NEW_KEY, 7, "1:" + NEW_KEY).afterSingletonsInstantiated()).isInstanceOf(StartRefusedException.class);
        assertThat(owner.queryForObject("select md5(string_agg(d::text, '|' order by id)) from device_registration d", String.class)).as("nothing changed").isEqualTo(before);
        assertThat(server(NEW_KEY, 7, "1:" + NEW_KEY).renew()).as("the command changes only what it can read").isEqualTo(new Result(1, 0, 1, 0));
        assertThat(owner.queryForObject("select count(*) from device_registration where push_token_key = 1", Integer.class)).isEqualTo(1);
        assertThatCode(() -> server(testKey, TEST_NUMBER, "7:" + NEW_KEY).afterSingletonsInstantiated()).doesNotThrowAnyException();
    }

    /** A key that is not there: the server starts and says it; the phone gets nothing and keeps its row; with the key back, or registered again, it works. */
    @Test
    void aMissingKeyIsSaidAndNothingIsDeleted(CapturedOutput output) throws Exception {
        Member m = resident();
        UUID installation = UUID.randomUUID();
        String token = token();
        register(m, installation, token);
        // written with a key that the running application of this test does not have
        assertThat(server(NEW_KEY, 7, "1:" + testKey).renew()).isEqualTo(new Result(1, 0, 0, 0));
        String before = rows().toString().replaceAll("last_seen_at=[^,}]*|\\[B@[0-9a-f]+", "");

        server(testKey, TEST_NUMBER, "").afterSingletonsInstantiated();
        assertThat(output.getAll()).contains("1 phones get no push: their tokens were written with the data key number 7, and this server does not have it");
        push(m);
        assertThat(phones.sentTo(m.getId())).isEmpty();
        assertThat(nts.delivery(m.getId(), Channel.PUSH)).containsEntry("status", "SKIPPED").containsEntry("reason", "NOT_SET_UP");
        assertThat(output.getAll()).contains("cannot be read: KEY_MISSING, key number 7").doesNotContain(token).doesNotContain(NEW_KEY).doesNotContain(testKey);
        assertThat(server(testKey, TEST_NUMBER, "").renew()).isEqualTo(new Result(0, 1, 0, 0));
        assertThat(rows().toString().replaceAll("last_seen_at=[^,}]*|\\[B@[0-9a-f]+", "")).as("nothing changed").isEqualTo(before);
        assertThat(DeviceTokens.read(cipher(NEW_KEY, 7, ""), rows().getFirst())).as("with the key it is still the token").isEqualTo(token);

        register(m, installation, token);
        push(m);
        assertThat(phones.sentTo(m.getId())).as("the app registers at its next start").hasSize(1);
    }

    /** A cipher text copied into the row of another phone does not open there: nobody gets the pushes of somebody else that way. */
    @Test
    void aTokenCopiedToAnotherRowGetsNothing() throws Exception {
        Member a = resident();
        Member b = resident();
        register(a, UUID.randomUUID(), token());
        register(b, UUID.randomUUID(), token());
        owner.update("update device_registration set push_token_cipher = (select push_token_cipher from device_registration where member_id = ?) where member_id = ?", b.getId(), a.getId());
        push(a);
        assertThat(phones.sent()).isEmpty();
        push(b);
        assertThat(phones.sentTo(b.getId())).hasSize(1);
    }

    /** V40: one of the two ways, never both and never none; the function gives counts and nothing else. */
    @Test
    void theDatabaseTakesATokenInOneWayOnly() throws Exception {
        Member m = resident();
        register(m, UUID.randomUUID(), token());
        for (String bad : List.of("push_token = 'readable-token-0123'", "push_token_cipher = null", "push_token_key = null", "push_token_key = 0", "push_token_cipher = '\\x00'")) {
            assertThatThrownBy(() -> owner.update("update device_registration set " + bad)).as(bad).hasMessageContaining("ck_device_registration_token");
        }
        assertThat(owner.queryForObject("select pg_get_function_result('hsp_rls.push_token_keys()'::regprocedure)", String.class))
                .isEqualTo("TABLE(society_id uuid, key_number smallint, devices bigint)");
        assertThat(app.queryForList("select * from hsp_rls.push_token_keys()")).singleElement().satisfies(r -> assertThat(r).containsEntry("society_id", m.getSocietyId()).containsEntry("devices", 1L));
    }

    /** The change of the key leaves a record of the operator or the system with counts only. */
    @Test
    void theChangeOfTheKeyIsRecorded() throws Exception {
        Member m = resident();
        String token = token();
        register(m, UUID.randomUUID(), token);
        server(NEW_KEY, 7, "1:" + testKey).renew();
        assertThat(owner.queryForList("select target_type, target_id, detail::text as detail from audit_log where action = 'DATA_KEY_CHANGED' and society_id = ?", m.getSocietyId())).singleElement()
                .satisfies(r -> {
                    assertThat(r).containsEntry("target_type", "push_tokens").containsEntry("target_id", null);
                    assertThat((String) r.get("detail")).contains("\"changed\": 1").contains("\"keyNumber\": 7").doesNotContain(token);
                });
        assertThat(server(NEW_KEY, 7, "").renew()).as("without the former key: nothing left to do").isEqualTo(new Result(0, 0, 0, 0));
    }

    /** An operator command does not run the check and the step; a server does. */
    @Test
    void aCommandDoesNotStartTheStep() {
        oldRow(resident(), token());
        DataCipher cipher = cipher(testKey, TEST_NUMBER, "");
        new PushTokenEncryption(new DeviceStore(jdbc, cipher), cipher, locks, audit, transactions, new MockEnvironment().withProperty("hsp.command", "rekey-data"), true).afterTheStart();
        assertThat(plain()).isEqualTo(1);
        server(cipher).afterTheStart();
        assertThat(plain()).isZero();
    }
}
