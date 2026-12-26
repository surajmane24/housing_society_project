package com.hsp.setup;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.HspApplication;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * US-4 (AC-4.1 to 4.4, 4.5 first part) and E-6. This class has its OWN empty database, because the set-up only works on
 * an empty system and the shared test database holds societies from other tests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureMockMvc
class FirstSetupIT {

    /** F-024: its own container with the two users (owner = container user, application role = hsp_app), no @ServiceConnection. */
    static final PostgreSQLContainer POSTGRES = TestDatabase.newContainer();

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void databaseUsers(DynamicPropertyRegistry registry) {
        TestDatabase.register(registry, POSTGRES);
    }

    @Autowired FirstSetupService setup;
    JdbcTemplate jdbc = OwnerJdbc.template(POSTGRES);
    @Autowired AuthApi api;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired com.hsp.common.testsupport.MutableClock clock;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    @BeforeEach
    void emptySystem() {
        // audit_log is append-only, also against TRUNCATE (V7): it is never emptied, and the tests count their own rows only
        jdbc.execute("truncate table mail_address_attempt, login_code, login_session, refresh_token, society_member, person, society cascade");
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    /** The address of the test data for this number, so {@code sender.lastCode(mobile)} finds the code. */
    private static final String EMAIL = TestPeople.emailOf("9876543210");

    private static FirstSetupService.Input input() {
        return FirstSetupService.Input.validated("Green Park Society", "Asha Patil", "98765 43210", EMAIL);
    }

    @Test
    void anEmptySystemGetsOneSocietyAndOneInvitedSocietyAdmin() {
        assertThat(setup.setUp(input())).isEqualTo(FirstSetupService.Result.CREATED);
        assertThat(count("society")).isEqualTo(1);
        assertThat(count("person")).isEqualTo(1);
        var member = jdbc.queryForMap("select * from society_member");
        assertThat(member).containsEntry("status", "INVITED").containsEntry("created_by", "operator");
        assertThat(member.get("invited_by")).isNull();
        assertThat(member.get("roles").toString()).contains("SOCIETY_ADMIN");
        assertThat(jdbc.queryForObject("select mobile from person", String.class)).isEqualTo("+919876543210");
        assertThat(jdbc.queryForMap("select email, email_confirmed_at from person")).containsEntry("email", EMAIL).containsEntry("email_confirmed_at", null);
        assertThat(jdbc.queryForObject("select name from society", String.class)).isEqualTo("Green Park Society");
        assertThat(jdbc.queryForObject("select created_by from society", String.class)).isEqualTo("operator");
        assertThat(jdbc.queryForObject("select society_id = (select id from society) from society_member", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select invite_expires_at > invited_at + interval '29 days' from society_member", Boolean.class)).isTrue();
        var event = jdbc.queryForMap("select * from audit_log where action = 'SETUP' and society_id = (select id from society)");
        assertThat(event).containsEntry("actor", "operator");
        assertThat(event.get("detail").toString()).doesNotContain("9876543210").contains("t***@example.in");
    }

    @Test
    void runningItAgainChangesNothing() {
        setup.setUp(input());
        String before = jdbc.queryForObject("select string_agg(id::text || version, ',') from (select id, version from society union all select id, version from person union all select id, version from society_member) x", String.class);
        assertThat(setup.setUp(input())).isEqualTo(FirstSetupService.Result.ALREADY_SET_UP);
        assertThat(setup.setUp(FirstSetupService.Input.validated("Other Society", "Someone Else", "9123456780", "other@example.in")))
                .isEqualTo(FirstSetupService.Result.ALREADY_SET_UP);
        assertThat(count("society")).isEqualTo(1);
        assertThat(count("person")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select string_agg(id::text || version, ',') from (select id, version from society union all select id, version from person union all select id, version from society_member) x", String.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'SETUP' and society_id = (select id from society)", Integer.class)).isEqualTo(1);
    }

    /**
     * F-024 AC-5.2: the society table shows the set-up (bound to a NEW id) no society at all, so "is there any society?" goes through
     * the narrow function and sees the society another database user made. No second society is created.
     */
    @Test
    void aDatabaseWithAnotherSocietyGetsNoSecondSociety() {
        jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, version, name) values (gen_random_uuid(), now(), 'owner', now(), 'owner', 0, 'Existing Society')");
        assertThat(setup.setUp(input())).isEqualTo(FirstSetupService.Result.ALREADY_SET_UP);
        assertThat(count("society")).isEqualTo(1);
        assertThat(count("person")).isZero();
        assertThat(jdbc.queryForObject("select name from society", String.class)).isEqualTo("Existing Society");
        // a society that was deleted still counts (the set-up runs on an empty system only)
        jdbc.update("update society set deleted_at = now()");
        assertThat(setup.setUp(input())).isEqualTo(FirstSetupService.Result.ALREADY_SET_UP);
        assertThat(count("society")).isEqualTo(1);
    }

    @Test
    void invalidInputStopsWithAMessageAndCreatesNothing() {
        assertThatThrownBy(() -> FirstSetupService.Input.validated("", "Asha", "9876543210", EMAIL)).hasMessageContaining("society name");
        assertThatThrownBy(() -> FirstSetupService.Input.validated("Society", "A", "9876543210", EMAIL)).hasMessageContaining("admin name");
        assertThatThrownBy(() -> FirstSetupService.Input.validated("Society", "Asha", "12345", EMAIL)).hasMessageContaining("mobile number");
        assertThatThrownBy(() -> FirstSetupService.Input.validated("Society", "Asha", null, EMAIL)).hasMessageContaining("mobile number");
        assertThatThrownBy(() -> FirstSetupService.Input.validated(null, "Asha", "9876543210", EMAIL)).hasMessageContaining("society name");
        for (String bad : new String[] {null, "", "asha", "Asha <asha@example.in>", "a@example.in, b@example.in", "a@example.in\r\nBcc: b@example.in"}) {
            assertThatThrownBy(() -> FirstSetupService.Input.validated("Society", "Asha", "9876543210", bad)).as(String.valueOf(bad))
                    .hasMessage("The admin needs a valid e-mail address, the login codes go there (HSP_SETUP_ADMIN_EMAIL).");
        }
        assertThat(count("society")).isZero();
        assertThat(count("person")).isZero();
    }

    @Test
    void twoOperatorsAtTheSameMomentCreateOneSociety() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<FirstSetupService.Result>> both = List.of(
                    pool.submit(() -> { go.await(); return setup.setUp(input()); }),
                    pool.submit(() -> { go.await(); return setup.setUp(input()); }));
            go.countDown();
            assertThat(List.of(both.get(0).get(), both.get(1).get()))
                    .containsExactlyInAnyOrder(FirstSetupService.Result.CREATED, FirstSetupService.Result.ALREADY_SET_UP);
            assertThat(count("society")).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void theFirstAdminCanLogInWithTheCodeAfterTheSetUp() throws Exception {
        setup.setUp(input());
        MobileNumber admin = MobileNumber.of("9876543210");
        api.requestCode(admin, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(admin, sender.lastCode(admin).orElseThrow(), "WEB").andExpect(status().isOk());
    }

    /** AC-4.5, data part: after the set-up the first admin logs in, sees the society, passes the welcome step and gets the People rights. */
    @Test
    void theFirstAdminSeesTheSocietyAndGetsPeopleRightsAfterTheWelcomeStep() throws Exception {
        setup.setUp(input());
        MobileNumber admin = MobileNumber.of("9876543210");
        api.requestCode(admin, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String token = com.jayway.jsonpath.JsonPath.read(api.login(admin, sender.lastCode(admin).orElseThrow(), "WEB")
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
        String me = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((String) com.jayway.jsonpath.JsonPath.read(me, "$.society.name")).isEqualTo("Green Park Society");
        assertThat((String) com.jayway.jsonpath.JsonPath.read(me, "$.status")).isEqualTo("INVITED");
        long version = ((Number) com.jayway.jsonpath.JsonPath.read(me, "$.version")).longValue();
        String activated = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/me/activation")
                .header("Authorization", "Bearer " + token).contentType("application/json")
                .content("{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + version + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((java.util.List<String>) com.jayway.jsonpath.JsonPath.read(activated, "$.permissions")).contains("PEOPLE_VIEW", "PEOPLE_INVITE");
        assertThat((String) com.jayway.jsonpath.JsonPath.read(activated, "$.status")).isEqualTo("ACTIVE");
    }

    @Test
    void thereIsNoEndpointAndNoPageForTheSetUp() {
        assertThat(mapping.getHandlerMethods().keySet()).noneMatch(info ->
                info.getPathPatternsCondition().getPatternValues().stream().anyMatch(p -> p.toLowerCase().contains("setup")));
    }

    // ---- the real command, started like `java -jar hsp-backend.jar setup` ------------------------------------

    /** Starts the application in command mode against this database and returns the exit code and what it printed. */
    private record CommandRun(int exitCode, String output, int port) {}

    private CommandRun command(String name, String... properties) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true));
        try {
            SpringApplication app = new SpringApplication(HspApplication.class);
            java.util.List<String> args = new java.util.ArrayList<>(List.of(name, "--spring.profiles.active=test",
                    "--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.username=" + TestDatabase.APP_USER,
                    "--spring.datasource.password=" + TestDatabase.APP_PASSWORD, "--spring.flyway.user=" + POSTGRES.getUsername(),
                    "--spring.flyway.password=" + POSTGRES.getPassword(), "--server.port=-1", "--hsp.command=" + name,
                    "--hsp.auth.cleanup-enabled=false", "--spring.main.banner-mode=off"));
            for (String p : properties) {
                args.add("--" + p);
            }
            try (ConfigurableApplicationContext ctx = app.run(args.toArray(String[]::new))) {
                int port = ctx instanceof WebServerApplicationContext w && w.getWebServer() != null ? w.getWebServer().getPort() : -1;
                return new CommandRun(SpringApplication.exit(ctx), captured.toString(), port);
            }
        } finally {
            System.setOut(original);
        }
    }

    @Test
    void theSetupCommandCreatesTheSocietyPrintsAMaskedNumberAndOpensNoPort() {
        CommandRun run = command("setup", "HSP_SETUP_SOCIETY_NAME=Green Park Society", "HSP_SETUP_ADMIN_NAME=Asha Patil",
                "HSP_SETUP_ADMIN_MOBILE=+91 98765 43210", "HSP_SETUP_ADMIN_EMAIL=" + EMAIL);
        assertThat(run.exitCode()).isZero();
        assertThat(run.output()).contains("Set-up done").contains("+91 ******3210").contains("t***@example.in").doesNotContain("9876543210");
        assertThat(run.port()).isLessThanOrEqualTo(0);
        assertThat(count("society")).isEqualTo(1);

        CommandRun again = command("setup", "HSP_SETUP_SOCIETY_NAME=Other", "HSP_SETUP_ADMIN_NAME=Someone", "HSP_SETUP_ADMIN_MOBILE=9123456780",
                "HSP_SETUP_ADMIN_EMAIL=other@example.in");
        assertThat(again.exitCode()).isZero();
        assertThat(again.output()).contains("Already set up");
        assertThat(count("society")).isEqualTo(1);
    }

    @Test
    void theSetupCommandRefusesBadInputWithExitCode2AndCreatesNothing() {
        CommandRun run = command("setup", "HSP_SETUP_SOCIETY_NAME=Green Park Society", "HSP_SETUP_ADMIN_NAME=Asha Patil",
                "HSP_SETUP_ADMIN_MOBILE=12345");
        assertThat(run.exitCode()).isEqualTo(2);
        assertThat(run.output()).contains("NOT DONE").contains("HSP_SETUP_ADMIN_MOBILE");
        assertThat(count("society")).isZero();
        assertThat(command("setup").exitCode()).isEqualTo(2);
        CommandRun noAddress = command("setup", "HSP_SETUP_SOCIETY_NAME=Green Park Society", "HSP_SETUP_ADMIN_NAME=Asha Patil", "HSP_SETUP_ADMIN_MOBILE=9876543210");
        assertThat(noAddress.exitCode()).isEqualTo(2);
        assertThat(noAddress.output()).contains("NOT DONE").contains("HSP_SETUP_ADMIN_EMAIL");
        assertThat(count("society")).isZero();
    }

    /** E-6: the only admin loses the number; the operator changes it, the old number stops working. */
    @Test
    void theChangeMobileCommandMovesThePersonAndEndsTheirSessions() throws Exception {
        setup.setUp(input());
        MobileNumber oldNumber = MobileNumber.of("9876543210");
        api.requestCode(oldNumber, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(oldNumber, sender.lastCode(oldNumber).orElseThrow(), "MOBILE").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from login_session where ended_at is null", Integer.class)).isEqualTo(1);

        CommandRun run = command("change-mobile", "HSP_SETUP_OLD_MOBILE=9876543210", "HSP_SETUP_NEW_MOBILE=9123456780");
        assertThat(run.exitCode()).isZero();
        assertThat(run.output()).contains("+91 ******3210").contains("+91 ******6780").doesNotContain("9123456780");
        assertThat(jdbc.queryForObject("select mobile from person", String.class)).isEqualTo("+919123456780");
        assertThat(jdbc.queryForObject("select count(*) from login_session where ended_at is null", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select end_reason from login_session", String.class)).isEqualTo("MOBILE_CHANGED");
        var event = jdbc.queryForMap("select * from audit_log where action = 'MOBILE_CHANGED' and target_id = (select id from person)");
        assertThat(event).containsEntry("actor", "operator");
        assertThat(event.get("detail").toString()).doesNotContain("9123456780");
        assertThat(jdbc.queryForObject("select updated_by from person", String.class)).isEqualTo("operator");

        // the old number no longer gets a code; the new one does
        clock.advance(java.time.Duration.ofSeconds(61));
        // the address of the person did not change (F-002 AC-6.6): both numbers would be mailed there
        int before = sender.mailsTo(EMAIL).size();
        api.requestCode(oldNumber, TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(sender.mailsTo(EMAIL)).hasSize(before);
        MobileNumber newNumber = MobileNumber.of("9123456780");
        api.requestCode(newNumber, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(newNumber, sender.lastCodeTo(EMAIL).orElseThrow(), "WEB").andExpect(status().isOk());
        clock.reset();
    }

    @Test
    void theChangeMobileCommandRefusesAnUnknownOldNumberAndANumberInUse() {
        setup.setUp(input());
        assertThat(command("change-mobile", "HSP_SETUP_OLD_MOBILE=9000000001", "HSP_SETUP_NEW_MOBILE=9123456780").exitCode()).isEqualTo(2);
        jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (gen_random_uuid(), now(), 't', now(), 't', 'Other', '+919123456780', 'other@example.in')");
        CommandRun inUse = command("change-mobile", "HSP_SETUP_OLD_MOBILE=9876543210", "HSP_SETUP_NEW_MOBILE=9123456780");
        assertThat(inUse.exitCode()).isEqualTo(2);
        assertThat(inUse.output()).doesNotContain("9123456780");
        assertThat(jdbc.queryForObject("select count(*) from person where mobile = '+919876543210'", Integer.class)).isEqualTo(1);
    }
}
