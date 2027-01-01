package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.store.AccessDirectory;
import java.sql.ResultSetMetaData;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** F-024 US-5 (AC-5.1, 5.3, 5.5): society and person are under row-level security; the narrow functions answer only what the business needs. */
class PlatformTablesRlsIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;
    @Autowired AccessDirectory directory;
    @Autowired ResidentAccessService residents;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** AC-5.1 */
    @Test
    void societyShowsOnlyTheOwnRowAndCannotBeDeleted() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        SocietyContext.runAs(a.societyId(), () -> {
            assertThat(tx.<List<UUID>>execute(s -> appJdbc.queryForList("select id from society", UUID.class))).containsExactly(a.societyId());
            assertThat(tx.<List<UUID>>execute(s -> appJdbc.queryForList("select id from society where id = ?", UUID.class, b.societyId()))).isEmpty();
            assertThat(tx.<Integer>execute(s -> appJdbc.update("update society set name = 'hijack' where id = ?", b.societyId()))).isZero();
            assertThat(tx.<Integer>execute(s -> appJdbc.update("update society set name = name where id = ?", a.societyId()))).isEqualTo(1);
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update("delete from society where id = ?", b.societyId())))
                    .hasStackTraceContaining("permission denied");
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update("delete from society where id = ?", a.societyId())))
                    .hasStackTraceContaining("permission denied");
            // a society can only be inserted for the society the transaction is bound to (the first-society set-up does exactly this)
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update(
                    "insert into society (id, created_at, created_by, updated_at, updated_by, version, name) values (gen_random_uuid(), now(), 'x', now(), 'x', 0, 'Rogue')")))
                    .hasStackTraceContaining("row-level security");
        });
        assertThat(owner.queryForObject("select name from society where id = ?", String.class, b.societyId())).isNotEqualTo("hijack");
        assertThat(owner.queryForObject("select count(*) from society where name = 'Rogue'", Long.class)).isZero();
    }

    /** AC-5.3 */
    @Test
    void personShowsOnlyPeopleOfTheOwnSociety() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        Long expected = owner.queryForObject("select count(distinct person_id) from society_member where society_id = ?", Long.class, a.societyId());
        SocietyContext.runAs(a.societyId(), () -> {
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from person", Long.class))).isEqualTo(expected);
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from person where id = ?", Long.class, b.tenantPersonId()))).isZero();
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from person where mobile = ?", Long.class, b.tenantMobile()))).isZero();
            assertThat(tx.<Integer>execute(s -> appJdbc.update("update person set name = 'hijack' where id = ?", b.tenantPersonId()))).isZero();
            assertThat(tx.<Integer>execute(s -> appJdbc.update("update person set name = name where id = ?", a.tenantPersonId()))).isEqualTo(1);
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> appJdbc.update("delete from person where id = ?", a.tenantPersonId())))
                    .hasStackTraceContaining("permission denied");
        });
        assertThat(owner.queryForObject("select name from person where id = ?", String.class, b.tenantPersonId())).isNotEqualTo("hijack");
        // outside any bound transaction a person cannot be inserted (AC-3.3), inside one it can, together with a membership (V34)
        assertThatThrownBy(() -> appJdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (gen_random_uuid(), now(), 'x', now(), 'x', 'N N', '+919000000998', 't9000000998@example.in')"))
                .hasStackTraceContaining("row-level security");
        UUID bound = UUID.randomUUID();
        SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(s -> {
            appJdbc.update("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 'x', now(), 'x', 'Bound Person', '+919000000997', 't9000000997@example.in')", bound);
            appJdbc.update("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) values (gen_random_uuid(), ?, now(), 'x', now(), 'x', ?, '{OWNER}', 'ACTIVE', now())", a.societyId(), bound);
        }));
        assertThat(owner.queryForObject("select count(*) from person where mobile = '+919000000997'", Long.class)).isEqualTo(1);
    }

    /**
     * AC-5.5, F-025 (V30): the login path gives the five access fields and the four fields of the code mail of the one person who may log in,
     * for any society, and nothing for others.
     */
    @Test
    void loginPathReturnsOnlyTheAccessAndMailFields() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        // no society in the thread: the society is not known before the login
        assertThat(SocietyContext.current()).isNull();
        owner.update("update person set email = 'Nisha.I@example.in' where id = ?", b.tenantPersonId());
        var found = directory.findForLogin(MobileNumber.of(b.tenantMobile().substring(3)), Instant.now()).orElseThrow();
        var access = found.access();
        assertThat(access.societyId()).isEqualTo(b.societyId());
        assertThat(access.memberId()).isEqualTo(b.tenantMemberId());
        assertThat(access.personId()).isEqualTo(b.tenantPersonId());
        assertThat(found.personName()).isEqualTo("Nisha Iyer");
        assertThat(found.email()).isEqualTo("Nisha.I@example.in");
        assertThat(found.language()).isEqualTo("en");
        assertThat(found.societyName()).isEqualTo(owner.queryForObject("select name from society where id = ?", String.class, b.societyId()));
        assertThat(found.toString()).doesNotContain("Nisha").doesNotContain("@");
        assertThat(directory.loadAccess(a.admin().member().getId(), Instant.now()).orElseThrow().societyId()).isEqualTo(a.societyId());
        assertThat(directory.findForLogin(MobileNumber.of("9000000000"), Instant.now())).isEmpty();
        List<String> columns = appJdbc.query("select * from hsp_rls.login_by_mobile(?, now())", rs -> {
            ResultSetMetaData md = rs.getMetaData();
            java.util.ArrayList<String> names = new java.util.ArrayList<>();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                names.add(md.getColumnName(i));
            }
            return names;
        }, b.tenantMobile());
        assertThat(columns).containsExactly("person_id", "member_id", "society_id", "roles", "status", "person_name", "language", "email",
                "email_confirmed", "society_name");
        assertThat(appJdbc.queryForObject("select count(*) from hsp_rls.access_by_member(?, now())", Long.class, UUID.randomUUID())).isZero();
        // the login times are written without a society in the thread, one row, no version change
        long version = owner.queryForObject("select version from society_member where id = ?", Long.class, b.tenantMemberId());
        directory.recordLogin(b.tenantMemberId());
        assertThat(owner.queryForObject("select last_login_at is not null from society_member where id = ?", Boolean.class, b.tenantMemberId())).isTrue();
        assertThat(owner.queryForObject("select version from society_member where id = ?", Long.class, b.tenantMemberId())).isEqualTo(version);
    }

    /** F-025 AC-5.2: a login confirms the address it was mailed to, once, and only while it is still the address of the person. */
    @Test
    void aLoginConfirmsOnlyTheAddressThePersonStillHas() throws Exception {
        RlsFixture.Data b = fixture.society("B");
        UUID person = b.tenantPersonId();
        String confirmed = "select email_confirmed_at is not null from person where id = ?";
        owner.update("update person set email = 'Nisha@example.in', email_confirmed_at = null where id = ?", person);
        long version = owner.queryForObject("select version from person where id = ?", Long.class, person);
        assertThat(directory.confirmLoginEmail(person, "other@example.in")).isFalse();
        assertThat(directory.confirmLoginEmail(UUID.randomUUID(), "nisha@example.in")).isFalse();
        assertThat(owner.queryForObject(confirmed, Boolean.class, person)).isFalse();
        assertThat(directory.confirmLoginEmail(person, "nisha@EXAMPLE.in")).isTrue();
        assertThat(owner.queryForObject(confirmed, Boolean.class, person)).isTrue();
        assertThat(directory.confirmLoginEmail(person, "nisha@example.in")).as("already confirmed").isFalse();
        assertThat(owner.queryForObject("select version from person where id = ?", Long.class, person)).isEqualTo(version);
        owner.update("update person set email = null, email_confirmed_at = null, email_exempt = true where id = ?", person);
        assertThat(directory.confirmLoginEmail(person, null)).as("no address").isFalse();
    }

    /** AC-5.5 */
    @Test
    void numberInUseAnswersOnlyYesOrNo() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        MobileNumber ofB = MobileNumber.of(b.tenantMobile().substring(3));
        assertThat(directory.mobileInUse(ofB)).isTrue();
        assertThat(directory.mobileInUse(MobileNumber.of("9000000001"))).isFalse();
        assertThat(directory.societyOfMobile(ofB)).contains(b.societyId());
        assertThat(directory.societyOfMobile(MobileNumber.of("9000000001"))).isEmpty();
        // the answer is a boolean and nothing else
        assertThat(appJdbc.queryForObject("select pg_typeof(hsp_rls.mobile_in_use(?))::text", String.class, b.tenantMobile())).isEqualTo("boolean");
        // in the society of A the person of B is not visible at all
        SocietyContext.runAs(a.societyId(), () -> assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from person where mobile = ?", Long.class, b.tenantMobile()))).isZero());
    }

    /** AC-5.5 */
    @Test
    void importLearnsOnlyWhichNumbersAreTaken() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        String free = "+919000000002";
        assertThat(directory.mobilesInUse(List.of(b.tenantMobile(), free))).containsExactly(b.tenantMobile());
        assertThat(directory.mobilesInUse(List.of())).isEmpty();
        assertThat(owner.queryForObject("select pg_get_function_result('hsp_rls.mobiles_in_use(text[])'::regprocedure)", String.class)).isEqualTo("SETOF text");
        Map<String, ResidentAccessService.KnownNumber> known = SocietyContext.runAs(a.societyId(),
                () -> residents.knownNumbers(List.of(b.tenantMobile(), a.tenantMobile(), free)));
        assertThat(known.keySet()).containsExactlyInAnyOrder(b.tenantMobile(), a.tenantMobile());
        assertThat(known.get(b.tenantMobile())).isEqualTo(new ResidentAccessService.KnownNumber(null, null, null));
        assertThat(known.get(a.tenantMobile()).memberId()).isEqualTo(a.tenantMemberId());
        assertThat(known.get(a.tenantMobile()).name()).isEqualTo("Nisha Iyer");
    }

    /** AC-5.5: the functions belong to the owner, run with the owner's rights, have a fixed search path, and only the right ones may be called. */
    @Test
    void narrowFunctionsAreOwnerOwnedSecurityDefinerWithAFixedSearchPath() {
        List<String> narrow = List.of("login_by_mobile", "confirm_login_email", "login_email_report", "access_by_member", "record_login", "any_society_exists", "mobile_in_use",
                "mobiles_in_use", "society_of_mobile", "bind_society", "current_society", "mac", "societies_with_auto_billing",
                // F-010 (V18, ADR-012 amendment): the same four checks for the notification functions
                "societies_with_notification_work", "purge_old_notifications", "release_push_token", "societies_with_auto_dues_reminders",
                // B-044 (V40, ADR-012 amendment): the numbers of the data keys in use, counts only
                "push_token_keys",
                // F-025 (V29, ADR-012 amendment): the number of active societies, and the mail counters
                "active_society_count", "purge_mail_counters",
                // F-007 (V21, ADR-012 X-10): the societies whose files the purge job has to delete
                "societies_with_file_work",
                // F-009 (V24, ADR-012 X-11): upload tries older than 24 hours
                "purge_upload_attempts",
                // F-012 (V28, ADR-012 amendment): export counts older than 24 hours
                "purge_export_attempts",
                // F-012.1 (V43, ADR-012 amendment): texts of old statements and payers nobody used for 24 months
                "purge_statement_texts",
                // F-025 (V32, ADR-012 amendment): counted actions older than 48 hours
                "purge_action_attempts",
                // F-025 (V33, ADR-012 amendment): devices nobody logged in on for 90 days
                "purge_known_devices",
                // B-073 (V36, ADR-012 amendment): warnings to the operator that ended 30 days ago
                "purge_operator_warnings",
                // B-089 (V37, ADR-012 amendment): passes of the operator that ended 24 hours ago
                "purge_operator_passes",
                // B-091 (V38, ADR-012 amendment): messages that found no place for 3 days
                "purge_held_mail",
                // B-096 (V38, ADR-012 amendment): two questions about one member of the bound society, asked of the record of actions
                "member_had_role_since", "login_changes_by_others",
                // B-028 (V34): run by its trigger only
                "person_needs_member",
                // F-009 (V25, ADR-012 X-12): the societies with work for the complaint clock
                "societies_with_complaint_work");
        for (String name : narrow) {
            Map<String, Object> f = owner.queryForMap("""
                    select p.prosecdef, pg_get_userbyid(p.proowner) as owner, coalesce(array_to_string(p.proconfig, ','), '') as config,
                           has_function_privilege(?, p.oid, 'EXECUTE') as app_may_run
                    from pg_proc p join pg_namespace n on n.oid = p.pronamespace where n.nspname = 'hsp_rls' and p.proname = ?""",
                    TestDatabase.APP_USER, name);
            assertThat(f.get("owner")).as(name).isEqualTo(POSTGRES.getUsername());
            if (name.equals("mac")) {
                assertThat(f.get("app_may_run")).as("mac may not be run by the app").isEqualTo(false);
            } else {
                assertThat(f.get("prosecdef")).as(name + " is security definer").isEqualTo(true);
                assertThat((String) f.get("config")).as(name).contains("search_path=pg_catalog, pg_temp");
                assertThat(f.get("app_may_run")).as(name + " may be run by the app").isEqualTo(!name.equals("person_needs_member"));
            }
        }
        assertThat(owner.queryForObject("select count(*) from pg_proc p join pg_namespace n on n.oid = p.pronamespace where n.nspname = 'hsp_rls'", Long.class))
                .isEqualTo((long) narrow.size());
        assertThat(Set.copyOf(narrow)).hasSize(narrow.size());
    }
}
