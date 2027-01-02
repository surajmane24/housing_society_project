package com.hsp.setup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.hsp.HspApplication;
import com.hsp.billing.dto.LivePayment;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.billing.service.ReferenceKey;
import com.hsp.billing.service.ReferenceKeyTest;
import com.hsp.common.paging.FlatLabelOrder;
import com.hsp.common.tenancy.DatabaseSocietyBinder;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.tenancy.StartRefusedException;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestPeople;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * B-030 (ADR-019, AC-B030.1 to .4) on databases as {@code infra/server} makes them, with an owner of the tables who is no superuser: the command {@code migrate}, and an
 * application that does not migrate, has no owner password, and refuses a database that is not at its version without changing it.
 */
class MigrationStepIT {

    private static final String KEY = "a-binding-key-for-tests-0123456789abcdef";
    /** The newest migration of this version: the last of the test-only ones, which the entities of the tests need. */
    private static final String NOW = "V9001";
    private static final String[] MIGRATIONS = {"classpath:db/migration", "classpath:db/testmigration"};

    private static final PostgreSQLContainer SERVER = TestDatabase.newServerContainer();

    private record Run(int code, String output) {}

    @BeforeAll
    static void start() {
        SERVER.start();
    }

    @AfterAll
    static void stop() {
        SERVER.stop();
    }

    // ---- helpers ----

    private static JdbcTemplate admin(String db) {
        return new JdbcTemplate(new DriverManagerDataSource(url(db), SERVER.getUsername(), SERVER.getPassword()));
    }

    private static String url(String db) {
        return SERVER.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + db + "$1");
    }

    /** One more database of this server; the scripts prepared only the first. */
    private static String database() {
        String db = "step_" + UUID.randomUUID().toString().substring(0, 8);
        admin(SERVER.getDatabaseName()).execute("create database " + db + " owner " + TestDatabase.SERVER_OWNER);
        return db;
    }

    private static Flyway owner(String db, String target) {
        return Flyway.configure().dataSource(url(db), TestDatabase.SERVER_OWNER, TestDatabase.SERVER_OWNER_PASSWORD).locations(MIGRATIONS)
                .placeholders(Map.of("approle", TestDatabase.APP_USER)).target(target).load();
    }

    private static List<String> settings(String db, String... more) {
        String profile = List.of(more).contains("--spring.profiles.active=prod") ? "prod" : "test";
        List<String> args = new ArrayList<>(List.of("--spring.profiles.active=" + profile, "--spring.datasource.url=" + url(db),
                "--spring.datasource.username=" + TestDatabase.APP_USER, "--spring.datasource.password=" + TestDatabase.APP_PASSWORD,
                "--spring.main.banner-mode=off", "--spring.flyway.locations=" + String.join(",", MIGRATIONS),
                // logging is global to the JVM: the JSON lines of prod would stay for every later class (see ProductionLikeConfig)
                "--logging.structured.format.console=", "--logging.pattern.level=%5p [%X{requestId:-}]"));
        java.util.Arrays.stream(more).filter(a -> !a.startsWith("--spring.profiles.active=")).forEach(args::add);
        return args;
    }

    private static Run migrate(String db, String user, String password, String... more) {
        List<String> args = new ArrayList<>(List.of("migrate"));
        args.addAll(settings(db, java.util.stream.Stream.concat(java.util.stream.Stream.of("--spring.flyway.user=" + user, "--spring.flyway.password=" + password), java.util.Arrays.stream(more))
                .toArray(String[]::new)));
        if (args.stream().noneMatch(a -> a.startsWith("--hsp.db.binding-key="))) {
            args.add("--hsp.db.binding-key=" + KEY);
        }
        PrintStream before = System.out;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out, true));
        try {
            return new Run(MigrateCommand.run(args.toArray(String[]::new)), out.toString());
        } finally {
            System.setOut(before);
        }
    }

    private static Run migrate(String db) {
        return migrate(db, TestDatabase.SERVER_OWNER, TestDatabase.SERVER_OWNER_PASSWORD);
    }

    /** The application of a server: no owner, no migration. */
    private static ConfigurableApplicationContext application(String db, String... more) {
        List<String> args = settings(db, "--server.port=0", "--hsp.db.migrate-at-start=false", "--spring.flyway.user=", "--spring.flyway.password=");
        args.addAll(List.of(more));
        if (args.stream().noneMatch(a -> a.startsWith("--hsp.db.binding-key="))) {
            args.add("--hsp.db.binding-key=" + KEY);
        }
        return new SpringApplication(HspApplication.class).run(args.toArray(String[]::new));
    }

    private static String refused(String db, String... more) {
        String before = picture(db);
        Throwable error = catchThrowable(() -> application(db, more).close());
        assertThat(error).as("the application must not start").isNotNull();
        Throwable cause = error;
        while (cause != null && !(cause instanceof StartRefusedException)) {
            cause = cause.getCause();
        }
        assertThat(cause).as(String.valueOf(NestedExceptionUtils.getMostSpecificCause(error))).isNotNull();
        assertThat(picture(db)).as("nothing in the database has changed").isEqualTo(before);
        return cause.getMessage();
    }

    /** Every table, column, right and function, the history and the number of rows of the tables that have data in these tests. */
    private static String picture(String db) {
        JdbcTemplate jdbc = admin(db);
        StringBuilder out = new StringBuilder();
        for (String sql : List.of(
                "select table_name || '.' || column_name || ' ' || data_type from information_schema.columns where table_schema in ('public', 'hsp_rls') order by 1",
                "select relname || ' ' || coalesce(relacl::text, '') || relrowsecurity from pg_class c join pg_namespace n on n.oid = relnamespace where nspname in ('public', 'hsp_rls') order by 1",
                "select proname || ' ' || md5(prosrc) || coalesce(proacl::text, '') from pg_proc p join pg_namespace n on n.oid = pronamespace where nspname = 'hsp_rls' order by 1")) {
            out.append(jdbc.queryForList(sql, String.class)).append('\n');
        }
        for (String table : List.of("flyway_schema_history", "society", "person", "society_member", "hsp_rls.binding_key")) {
            if (jdbc.queryForObject("select to_regclass(?) is not null", Boolean.class, table)) {
                out.append(table).append(jdbc.queryForList("select md5(coalesce(string_agg(t::text, '|' order by t::text), '')) from " + table + " t", String.class)).append('\n');
            }
        }
        return out.toString();
    }

    /** The application can bind a society, so it has the right key, and it sees the rows of this society only. */
    private static void works(ConfigurableApplicationContext app, UUID society, int people) {
        assertThat(app.getBean(DatabaseSocietyBinder.class).isReady()).isTrue();
        JdbcTemplate jdbc = app.getBean(JdbcTemplate.class);
        TransactionTemplate tx = new TransactionTemplate(app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        assertThat(SocietyContext.runAs(society, () -> tx.<Integer>execute(s -> jdbc.queryForObject("select count(*) from society_member", Integer.class)))).isEqualTo(people);
        assertThat(SocietyContext.runAs(UUID.randomUUID(), () -> tx.<Integer>execute(s -> jdbc.queryForObject("select count(*) from society_member", Integer.class)))).isZero();
    }

    private static UUID societyWithAMember(String db) {
        JdbcTemplate jdbc = admin(db);
        UUID society = UUID.randomUUID();
        UUID person = UUID.randomUUID();
        String mobile = "+917960000001";
        jdbc.update("insert into society (id, created_at, created_by, updated_at, updated_by, name) values (?, now(), 't', now(), 't', 'Old Society')", society);
        OwnerJdbc.together(jdbc, () -> {
            jdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 't', now(), 't', 'Asha Rao', ?, ?)", person,
                    mobile, TestPeople.emailOf(mobile));
            jdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at)"
                    + " values (gen_random_uuid(), ?, now(), 't', now(), 't', ?, '{OWNER}', 'ACTIVE', now())", society, person);
        });
        return society;
    }

    // ---- tests ----

    /** AC-B030.1, .3, .4. */
    @Test
    void anEmptyDatabaseIsRefusedThenMigratedByAnOwnerWithoutSuperuserRights() {
        String db = SERVER.getDatabaseName();
        assertThat(refused(db)).isEqualTo("The database is empty, this version needs " + NOW + ". Run the migration step first.");
        assertThat(admin(db).queryForObject("select rolsuper or rolcreaterole or rolcreatedb or rolbypassrls from pg_roles where rolname = ?", Boolean.class, TestDatabase.SERVER_OWNER)).isFalse();

        Run first = migrate(db);
        assertThat(first.output()).contains("Migration done. The database was empty and is at " + NOW + " now.").doesNotContain(TestDatabase.SERVER_OWNER_PASSWORD).doesNotContain(KEY);
        assertThat(first.code()).isZero();
        assertThat(admin(db).queryForList("select distinct tableowner::text from pg_tables where schemaname in ('public', 'hsp_rls')", String.class)).containsExactly(TestDatabase.SERVER_OWNER);

        UUID society = societyWithAMember(db);
        String before = picture(db);
        try (ConfigurableApplicationContext app = application(db)) {
            works(app, society, 1);
            assertThat(app.getEnvironment().getProperty("spring.flyway.password")).isEmpty();
            assertThat(app.getEnvironment().getProperty("DB_OWNER_PASSWORD")).isNull();
        }
        assertThat(picture(db)).as("a start changes nothing").isEqualTo(before);

        Run second = migrate(db);
        assertThat(second.code()).isZero();
        assertThat(second.output()).contains("The database is at " + NOW + " already. Nothing was migrated.");
        assertThat(picture(db)).isEqualTo(before);
    }

    /** AC-B030.2, .4: the way of a database of the version before F-025's end, with data. */
    @Test
    void aDatabaseAtV33WithDataIsRefusedUnchangedThenMigrated() {
        String db = database();
        owner(db, "33").migrate();
        UUID society = societyWithAMember(db);
        assertThat(refused(db)).isEqualTo("The database is older than V36, this version needs " + NOW + ". Run the migration step first.");
        assertThat(admin(db).queryForObject("select max(version::int) from flyway_schema_history", Integer.class)).isEqualTo(33);

        Run run = migrate(db);
        assertThat(run.output()).contains("The database was at V33 and is at " + NOW + " now.");
        try (ConfigurableApplicationContext app = application(db)) {
            works(app, society, 1);
        }
    }

    /** B-044 (AC-B044.2, .3): a phone from before V40, the step without any data key, then a real start: its token is encrypted. Another key under the same number: no start. */
    @Test
    void aPhoneFromBeforeV40IsEncryptedAtTheFirstStart() {
        String db = database();
        owner(db, "39").migrate();
        UUID society = societyWithAMember(db);
        JdbcTemplate jdbc = admin(db);
        UUID member = jdbc.queryForObject("select id from society_member", UUID.class);
        UUID session = UUID.randomUUID();
        jdbc.update("insert into login_session (id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at) select ?, person_id, id, society_id, 'MOBILE', now(), now(),"
                + " now() + interval '1 day' from society_member", session);
        jdbc.update("insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, app_language, created_at,"
                + " last_seen_at) values (gen_random_uuid(), ?, ?, ?, gen_random_uuid(), 'ANDROID', 'FCM', 'token-from-before-V40', repeat('a', 64), 'en', now(), now())", society, member, session);
        assertThat(migrate(db).output()).contains("The database was at V39 and is at " + NOW + " now.");
        assertThat(jdbc.queryForObject("select push_token from device_registration", String.class)).as("the step has no key and changes no token").isEqualTo("token-from-before-V40");

        application(db, "--hsp.notification.token-step-enabled=true").close();
        java.util.Map<String, Object> row = jdbc.queryForMap("select * from device_registration");
        assertThat(row).containsEntry("push_token", null).containsEntry("push_token_key", 1);
        String key = java.util.Base64.getEncoder().encodeToString("another-data-key-of-this-test-01".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(refused(db, "--hsp.notification.token-step-enabled=true", "--hsp.data-key.value=" + key)).startsWith("The server does not start: the data key number 1 ").doesNotContain(key);
        assertThat(java.util.Arrays.equals((byte[]) jdbc.queryForMap("select * from device_registration").get("push_token_cipher"), (byte[]) row.get("push_token_cipher"))).isTrue();
        application(db, "--hsp.notification.token-step-enabled=true").close();
    }

    /** AC-B030.2 for every database after this one: both versions are named. */
    @Test
    void aDatabaseThatIsBehindNewerOrChangedIsRefused() {
        String db = database();
        owner(db, "36").migrate();
        assertThat(refused(db)).isEqualTo("The database is at V36, this version needs " + NOW + ". Run the migration step first.");
        assertThat(migrate(db).output()).contains("The database was at V36 and is at " + NOW + " now.");

        JdbcTemplate jdbc = admin(db);
        jdbc.update("update flyway_schema_history set checksum = checksum + 1 where version = '20'");
        assertThat(refused(db)).contains("its migration V20 is not the one of this version");
        jdbc.update("update flyway_schema_history set checksum = checksum - 1 where version = '20'");

        jdbc.update("insert into flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)"
                + " values (900, '9900', 'later', 'SQL', 'V9900__later.sql', 1, 'x', 1, true)");
        assertThat(refused(db)).isEqualTo("The database is at V9900 and this version does not know V9900. Start the version that belongs to the database.");
        jdbc.update("delete from flyway_schema_history where version = '9900'");
        application(db).close();
    }

    /** ADR-012 D-11: the key comes from the operator; the step stores it, and only the same value works. */
    @Test
    void theBindingKeyIsTheOneOfTheStep() {
        String db = database();
        assertThat(migrate(db).code()).isZero();
        String other = "another-binding-key-for-tests-0123456789";
        assertThat(refused(db, "--hsp.db.binding-key=" + other)).contains("HSP_DB_BINDING_KEY is not the key that the migration step stored").doesNotContain(other);
        // a new key: the step again, then the application with it
        assertThat(migrate(db, TestDatabase.SERVER_OWNER, TestDatabase.SERVER_OWNER_PASSWORD, "--hsp.db.binding-key=" + other).code()).isZero();
        assertThat(refused(db)).contains("HSP_DB_BINDING_KEY");
        application(db, "--hsp.db.binding-key=" + other).close();
        assertThat(admin(db).queryForObject("select has_table_privilege(?, 'hsp_rls.binding_key', 'SELECT')", Boolean.class, TestDatabase.APP_USER)).isFalse();
    }

    /** The step says why it could not work, in one line, and with the exit code 2. */
    @Test
    void theStepThatCannotWorkSaysSo() {
        String db = database();
        Run wrong = migrate(db, TestDatabase.SERVER_OWNER, "not-the-password");
        assertThat(wrong.code()).isEqualTo(2);
        assertThat(wrong.output()).contains("NOT DONE. ").doesNotContain("not-the-password");
        // AC-B030.1: on a server the owner is no superuser
        Run superuser = migrate(db, SERVER.getUsername(), SERVER.getPassword(), "--spring.profiles.active=prod");
        assertThat(superuser.output()).contains("NOT DONE. The owner of the tables (DB_OWNER_USERNAME) is a superuser of the database.");
        assertThat(superuser.code()).isEqualTo(2);
        assertThat(admin(db).queryForObject("select to_regclass('flyway_schema_history') is null", Boolean.class)).isTrue();
    }

    /** B-074 (AC-B074.2) and B-075: what was taken away before V41 is as it was, and the value that was made from a text that is gone is replaced; the others stay. */
    @Test
    void removalsFromBeforeV41StayAsTheyWere() {
        String db = database();
        owner(db, "40").migrate();
        UUID society = societyWithAMember(db);
        JdbcTemplate jdbc = admin(db);
        UUID member = jdbc.queryForObject("select id from society_member", UUID.class);
        String old = "ab".repeat(32);
        String columns = "id, society_id, created_at, created_by, updated_at, updated_by, ";
        String audited = "?, ?, now(), 't', now(), 't', ";
        String complaint = "insert into complaint (" + columns + "number, category, about, place, title, title_removed_at, description, status, raised_by_member_id, raised_at, answer_by, solve_from,"
                + " solve_by, last_public_at, request_key, request_hash) values (" + audited + "?, 'LIFT', 'COMMON_AREA', 'B wing lift', ?, ?::timestamptz, 'It stops between two floors.', 'OPEN', ?, now(),"
                + " now() + interval '4 hours', now(), now() + interval '2 days', now(), gen_random_uuid(), ?)";
        String entry = "insert into complaint_entry (" + columns + "complaint_id, kind, audience, happened_at, actor_member_id, actor_side, round, text, text_removed_at, removed_kind, reason, request_key,"
                + " request_hash) values (" + audited + "?, ?, ?, now() - ? * interval '1 minute', ?, 'HANDLER', 1, ?, ?::timestamptz, ?, ?, gen_random_uuid(), ?)";
        UUID removed = UUID.randomUUID();
        UUID whole = UUID.randomUUID();
        jdbc.update(complaint, removed, society, 1, null, "2026-12-01 10:00:00+00", member, old);
        jdbc.update(complaint, whole, society, 2, "Lift stops", null, member, old);
        UUID gone = UUID.randomUUID();
        UUID there = UUID.randomUUID();
        UUID why = UUID.randomUUID();
        UUID firstWork = UUID.randomUUID();
        UUID lastWork = UUID.randomUUID();
        jdbc.update(entry, gone, society, whole, "COMMENT", "ALL", 5, member, null, "2026-12-01 11:00:00+00", null, null, old);
        jdbc.update(entry, there, society, whole, "COMMENT", "ALL", 4, member, "Hello?", null, null, null, old);
        jdbc.update(entry, why, society, removed, "TEXT_REMOVED", "HANDLERS", 3, member, null, null, "TITLE", "It names a neighbour", old);
        jdbc.update(entry, firstWork, society, whole, "WORK_GIVEN_CHANGED", "HANDLERS", 2, member, null, null, null, null, old);
        jdbc.update(entry, lastWork, society, whole, "WORK_GIVEN_CHANGED", "HANDLERS", 1, member, null, null, null, null, old);
        String kept = "select id, status, title, title_removed_at, description, place, search_text, version, updated_at from complaint order by number";
        String keptEntries = "select id, kind, text, text_removed_at, removed_kind, reason, actor_member_id, happened_at, request_key, version, updated_at from complaint_entry order by happened_at";
        List<java.util.Map<String, Object>> before = jdbc.queryForList(kept);
        List<java.util.Map<String, Object>> entriesBefore = jdbc.queryForList(keptEntries);

        assertThat(migrate(db).output()).contains("The database was at V40 and is at " + NOW + " now.");

        assertThat(jdbc.queryForList(kept)).isEqualTo(before);
        assertThat(jdbc.queryForList(keptEntries)).isEqualTo(entriesBefore);
        assertThat(jdbc.queryForObject("select count(*) from complaint where place_removed_at is not null", Integer.class)).isZero();
        assertThat(jdbc.queryForList("select id from complaint where request_hash = ?", UUID.class, old)).containsExactly(whole);
        assertThat(jdbc.queryForList("select id from complaint_entry where request_hash = ?", UUID.class, old)).containsExactlyInAnyOrder(there, why, lastWork);
        assertThat(jdbc.queryForList("select request_hash from complaint_entry union select request_hash from complaint", String.class)).hasSize(4).allMatch(h -> h.matches("[0-9a-f]{64}"));
    }

    /** F-012.1 (design 16.9): V45 on a database that is in use, as an owner without superuser rights. Every stored reference gets its key, none changes, and the index is used. */
    @Test
    void referencesFromBeforeV45GetTheirKey() {
        String db = database();
        owner(db, "44").migrate();
        UUID society = societyWithAMember(db);
        JdbcTemplate jdbc = admin(db);
        UUID member = jdbc.queryForObject("select id from society_member", UUID.class);
        String audited = "gen_random_uuid(), '" + society + "', now(), 't', now(), 't', ";
        String common = "id, society_id, created_at, created_by, updated_at, updated_by, ";
        jdbc.update("insert into wing (" + common + "code) values (" + audited + "'A')");
        UUID wing = jdbc.queryForObject("select id from wing", UUID.class);
        jdbc.update("insert into flat (" + common + "wing_id, number, floor, type, use, area) values (" + audited + "?, '1', 1, 'TWO_BHK', 'RESIDENTIAL', 850)", wing);
        UUID flat = jdbc.queryForObject("select id from flat", UUID.class);
        List<String> references = List.copyOf(ReferenceKeyTest.KEYS.keySet());
        // the made-up references first, then as many others as a society of some years has, every second as bank transfer, and cash without a reference
        String payment = "insert into payment (" + common + "flat_id, wing_id, flat_label, amount, mode, reference, received_on, receipt_date, financial_year, number_in_year, receipt_number, received_from,"
                + " recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash) select " + audited + "?, ?, 'A-1', 100, r.mode, r.reference, '2026-12-02', '2026-12-02', '2026-27', r.n,"
                + " 'R/2026-27/' || lpad(r.n::text, 6, '0'), 'Asha Rao', ?, 'Asha Rao', 'Old Society', gen_random_uuid(), repeat('a', 64) from ";
        for (int i = 0; i < references.size(); i++) {
            jdbc.update(payment + "(select ?::int as n, 'UPI' as mode, ?::text as reference) r", flat, wing, member, i + 1, references.get(i));
        }
        jdbc.update(payment + "(select g as n, case g % 10 when 0 then 'CASH' when 1 then 'BANK_TRANSFER' else 'UPI' end as mode, case g % 10 when 0 then null else '00007' || lpad(g::text, 11, '0') end as reference"
                + " from generate_series(1000, 21000) g) r", flat, wing, member);
        jdbc.update("insert into bank_account (" + common + "name, last4) values (" + audited + "'Current account', '4321')");
        jdbc.update("insert into bank_statement (" + common + "bank_account_id, file_name, rows_read, rows_skipped, known_lines, uploaded_by_member_id, uploaded_at, request_key)"
                + " select " + audited + "id, 'statement.csv', 1, 0, 0, ?, now(), gen_random_uuid() from bank_account", member);
        String line = "insert into statement_line (" + common + "statement_id, bank_account_id, row_no, txn_date, amount, line_key, occurrence, reference, reference_typed, bank_text, kind, mode, state) select " + audited
                + "s.id, s.bank_account_id, 1, '2026-12-02', 100, md5(random()::text) || md5(random()::text), 1, ?, ?, 'MADE UP', 'TRANSFER', 'UPI', 'NO_MATCH' from bank_statement s";
        references.forEach(r -> {
            jdbc.update(line, r, null);
            jdbc.update(line, null, r);
            jdbc.update(line, "READ000000001", r);
        });
        jdbc.update(line, (Object) null, (Object) null);
        jdbc.update(line.replace("1, ?, ?, 'MADE UP'", "1, '00007' || lpad(g::text, 11, '0'), ?, 'MADE UP'") + " cross join generate_series(1000, 11000) g", (Object) null);
        List<String> tables = List.of("payment", "statement_line");
        Map<String, List<Map<String, Object>>> before = new java.util.LinkedHashMap<>();
        tables.forEach(t -> before.put(t, jdbc.queryForList("select * from " + t + " order by id")));

        assertThat(migrate(db).output()).contains("The database was at V44 and is at " + NOW + " now.");

        tables.forEach(table -> {
            List<Map<String, Object>> after = jdbc.queryForList("select * from " + table + " order by id");
            assertThat(after).hasSameSizeAs(before.get(table)).allSatisfy(r -> {
                String used = r.get("reference_typed") != null ? (String) r.get("reference_typed") : (String) r.get("reference");
                assertThat(r.remove("reference_key")).as(table + " " + used).isEqualTo(ReferenceKey.key(used));
            });
            assertThat(after.stream().map(Map::toString).toList()).as(table + ": the rest is as it was").isEqualTo(before.get(table).stream().map(Map::toString).toList());
        });
        jdbc.execute("analyze payment, statement_line");
        try (ConfigurableApplicationContext app = application(db)) {
            works(app, society, 1);
            List<String> found = SocietyContext.runAs(society, () -> app.getBean(PaymentQueryService.class).liveByReferences(List.of("633700000501"))).stream()
                    .map(LivePayment::reference).toList();
            assertThat(found).containsExactlyInAnyOrder("633700000501", "0000633700000501", "0633700000501", "ABCDEFGHIJKLMNOPQRSTUVW633700000501");
            TransactionTemplate tx = new TransactionTemplate(app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
            UUID account = jdbc.queryForObject("select id from bank_account", UUID.class);
            for (String table : tables) {
                List<String> plan = SocietyContext.runAs(society, () -> tx.<List<String>>execute(x -> app.getBean(JdbcTemplate.class).queryForList("explain select id from " + table
                        + " where society_id = ? and reference_key in ('633700000501', '700000001500') and " + (table.equals("payment") ? "status = 'RECORDED'" : "bank_account_id = '" + account + "'"),
                        String.class, society)));
                assertThat(String.join("\n", plan)).as("for the role of the application, without any help").contains("ix_" + table + "_reference_key").containsPattern("Index Cond: [^\\n]*reference_key");
            }
        }
    }

    /** B-043: V42 on a database that is in use, as an owner without superuser rights: every stored label gets its key, none is refused or cut, and nothing else changes. */
    @Test
    void labelsFromBeforeV42GetTheirOrder() {
        String db = database();
        owner(db, "41").migrate();
        UUID society = societyWithAMember(db);
        JdbcTemplate jdbc = admin(db);
        UUID member = jdbc.queryForObject("select id from society_member", UUID.class);
        // the longest texts the columns take, long runs of digits, zeros in front, no digit, capitals, and letters that no wing or flat can have today
        List<String> wings = List.of("9999999999", "0000000001", "B2C3D4E5F6", "a", "TOWERSOUTH");
        List<String> numbers = List.of("9999999999", "0000000000", "1/2-3/4-5A", "S", "007", "7");
        List<String> labels = List.of("9".repeat(30), "0".repeat(30), "1a".repeat(15), "Penthouse", "A-0007", "a-7", "A-10", "A-2", "ए विंग-१०", "ब-10", "ब-2", "É-10", "", "अ".repeat(30));
        String audited = "gen_random_uuid(), '" + society + "', now(), 't', now(), 't', ";
        String common = "id, society_id, created_at, created_by, updated_at, updated_by, ";
        UUID wing = null;
        for (String code : wings) {
            jdbc.update("insert into wing (" + common + "code) values (" + audited + "?)", code);
            wing = jdbc.queryForObject("select id from wing where code = ?", UUID.class, code);
        }
        for (String number : numbers) {
            jdbc.update("insert into flat (" + common + "wing_id, number, floor, type, use, area) values (" + audited + "?, ?, 1, 'TWO_BHK', 'RESIDENTIAL', 850)", wing, number);
        }
        UUID flat = jdbc.queryForObject("select id from flat where number = 'S'", UUID.class);
        jdbc.update("insert into bill_run (" + common + "billing_month, trigger_kind, started_at, finished_at, status) values (" + audited + "'2026-12-01', 'SYSTEM', now(), now(), 'DONE')");
        UUID run = jdbc.queryForObject("select id from bill_run", UUID.class);
        int n = 0;
        for (String label : labels) {
            n++;
            jdbc.update("insert into bill_run_skip (" + common + "bill_run_id, flat_id, flat_label, reason) values (" + audited + "?, ?, ?, 'NOTHING_TO_CHARGE')", run, flat, label);
            jdbc.update("insert into bill (" + common + "bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year, number_in_year, bill_number, bill_date, due_date,"
                    + " billed_to, total, status, cancelled_at, cancelled_by_member_id, cancel_reason) values (" + audited + "?, ?, ?, ?, 'RESIDENTIAL', 850, 'CARPET', '2026-12-01', '2026-27', ?, ?, '2026-12-01', '2026-12-16',"
                    + " '{Asha Rao}', 100, 'CANCELLED', now(), ?, 'Made by mistake')", run, flat, wing, label, n, "2026-27/" + String.format("%06d", n), member);
            jdbc.update("insert into payment (" + common + "flat_id, wing_id, flat_label, amount, mode, received_on, receipt_date, financial_year, number_in_year, receipt_number, received_from,"
                    + " recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash) values (" + audited + "?, ?, ?, 100, 'CASH', '2026-12-02', '2026-12-02', '2026-27', ?, ?, 'Asha Rao', ?, 'Asha Rao',"
                    + " 'Old Society', gen_random_uuid(), repeat('a', 64))", flat, wing, label, n, "R/2026-27/" + String.format("%06d", n), member);
        }
        Map<String, String> sortOf = new java.util.LinkedHashMap<>(Map.of("wing", "code", "flat", "number", "bill", "flat_label", "payment", "flat_label", "bill_run_skip", "flat_label"));
        Map<String, List<Map<String, Object>>> before = new java.util.LinkedHashMap<>();
        sortOf.keySet().forEach(t -> before.put(t, jdbc.queryForList("select * from " + t + " order by id")));

        assertThat(migrate(db).output()).contains("The database was at V41 and is at " + NOW + " now.");

        sortOf.forEach((table, label) -> {
            List<Map<String, Object>> after = jdbc.queryForList("select * from " + table + " order by id");
            assertThat(after).hasSameSizeAs(before.get(table)).allSatisfy(r -> assertThat(r.remove(label + "_sort")).as(table + " " + r.get(label)).isEqualTo(FlatLabelOrder.key((String) r.get(label))));
            after.forEach(r -> r.remove("reference_key")); // V45 puts one more made column beside these rows
            assertThat(after.stream().map(Map::toString).toList()).as(table + ": the rest is as it was").isEqualTo(before.get(table).stream().map(Map::toString).toList());
        });
        assertThat(jdbc.queryForList("select flat_label from bill order by flat_label_sort, flat_label collate \"C\"", String.class)).isEqualTo(labels.stream().sorted(FlatLabelOrder.NATURAL).toList())
                .containsSubsequence("A-2", "A-0007", "a-7", "A-10", "ब-2", "ब-10");
        // the application starts on it, and what it writes gets a key too
        try (ConfigurableApplicationContext app = application(db)) {
            works(app, society, 1);
            JdbcTemplate own = app.getBean(JdbcTemplate.class);
            TransactionTemplate tx = new TransactionTemplate(app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
            String key = SocietyContext.runAs(society, () -> tx.<String>execute(s -> {
                own.update("update wing set code = 'K12' where code = 'a'");
                return own.queryForObject("select code_sort from wing where code = 'K12'", String.class);
            }));
            assertThat(key).isEqualTo(FlatLabelOrder.key("K12"));
        }
    }

    /** AC-B106.1: a backup in a new database: V13 is in its history, but the right to make temporary tables is back. Refused before anything is changed. */
    @Test
    void aRoleWithTooManyRightsIsRefusedBeforeTheMigration() {
        String db = database();
        owner(db, "36").migrate();
        societyWithAMember(db);
        admin(db).execute("grant temporary on database " + db + " to public");
        String before = picture(db);

        Run run = migrate(db);
        assertThat(run.output()).contains("NOT DONE. Nothing was changed. the database user of DB_USERNAME (" + TestDatabase.APP_USER + ") can create temporary tables")
                .contains("REVOKE TEMPORARY ON DATABASE").doesNotContain("NOT READY");
        assertThat(run.code()).isEqualTo(2);
        assertThat(picture(db)).isEqualTo(before);

        // the step did not take the right away by itself; when the operator has, it works
        admin(db).execute("revoke temporary on database " + db + " from public");
        assertThat(migrate(db).output()).contains("The database was at V36 and is at " + NOW + " now.");
        // and a database at the newest version is looked at too
        admin(db).execute("grant temporary on database " + db + " to public");
        assertThat(migrate(db).output()).contains("NOT DONE. Nothing was changed. ");
    }

    /** AC-B106.2: a fault that shows only afterwards (the right comes through a second role, which V13 does not know): the line says that the migrations are applied. */
    @Test
    void aFaultThatShowsAfterTheMigrationNamesTheVersion() {
        for (String from : new String[] {null, "12"}) {
            String db = database();
            if (from != null) {
                owner(db, from).migrate();
            }
            String role = "second_" + db;
            admin(db).execute("create role " + role);
            try {
                admin(db).execute("grant temporary on database " + db + " to " + role);
                admin(db).execute("grant " + role + " to " + TestDatabase.APP_USER);
                Run run = migrate(db);
                assertThat(run.output()).contains("The migrations are applied: the database is at " + NOW + ". NOT READY, the server will not start: the database user of DB_USERNAME (")
                        .contains("can create temporary tables").doesNotContain("NOT DONE").doesNotContain("Nothing was changed").doesNotContain("Migration done");
                assertThat(run.code()).isEqualTo(2);
                assertThat(admin(db).queryForObject("select max(version::int)::text from flyway_schema_history", String.class)).isEqualTo(NOW.substring(1));
            } finally {
                admin(db).execute("revoke temporary on database " + db + " from " + role);
                admin(db).execute("drop role " + role);
            }
            assertThat(migrate(db).output()).contains("The database is at " + NOW + " already. Nothing was migrated.");
        }
    }
}
