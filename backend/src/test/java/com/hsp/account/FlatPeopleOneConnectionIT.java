package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.service.PeopleAdminLimit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-116 (BUG-6): the server has ONE connection here, so a request that waits for a second one while it holds the first can never get it. Every person whose number
 * was looked at counts, whatever ends the request, exactly once.
 */
@TestPropertySource(properties = {"spring.datasource.hikari.maximum-pool-size=1", "spring.datasource.hikari.connection-timeout=3000"})
class FlatPeopleOneConnectionIT extends AccountTestBase {

    @Autowired PlatformTransactionManager transactions;
    @Autowired PeopleAdminLimit limit;

    private LoggedIn admin;
    private FlatApi flats;
    private String flat;
    private String used;

    @BeforeEach
    void oneFlatWithAnOwner() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        flats = new FlatApi(mvc);
        flat = flats.flat(admin, flats.wing(admin, "A"), "1");
        Member first = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        flats.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(first.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + flats.flatVersion(admin, flat)
                + "}").andExpect(status().isCreated());
        used = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE).getPerson().getMobile().e164();
    }

    private ResultActions tenancy(String... people) throws Exception {
        return flats.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + String.join(",", people) + "],\"primaryIndex\":0,\"movedInOn\":\"" + BusinessTime.today(clock)
                + "\",\"flatVersion\":" + flats.flatVersion(admin, flat) + "}");
    }

    private static String someone() {
        return FlatApi.newPerson("Omkar Test", TestLogin.randomMobile().e164());
    }

    private String taken() {
        return FlatApi.newPerson("Omkar Test", used);
    }

    private int counted() {
        return owner.queryForObject("select count(*) from action_attempt where member_id = ? and action = 'PEOPLE_ADMIN'", Integer.class, admin.member().getId());
    }

    /** Who made the records of the refusals. */
    private List<String> records() {
        return owner.queryForList("select actor from audit_log where action = 'ADMIN_ACTION_REFUSED' and target_id = ?", String.class, admin.member().getId());
    }

    private void whileTheDatabaseRefuses(String table, String when, Request request) throws Exception {
        owner.execute("create or replace function test_not_now() returns trigger language plpgsql as $$ begin raise exception 'not now'; end $$");
        owner.execute("create trigger test_not_now before insert on " + table + " for each row when (" + when + " and new.society_id = '" + admin.society().getId()
                + "') execute function test_not_now()");
        try {
            request.send();
        } finally {
            owner.execute("drop trigger test_not_now on " + table);
            owner.execute("drop function test_not_now()");
        }
    }

    private interface Request {
        void send() throws Exception;
    }

    /** Refused, ended by a mistake, ended by the program itself, saved: counted before the answer is there. */
    @Test
    void whateverEndsTheRequestItCountsWithoutASecondConnection() throws Exception {
        tenancy(someone(), someone(), taken()).andExpect(status().isConflict());
        assertThat(counted()).as("refused").isEqualTo(3);
        tenancy(someone(), FlatApi.existing(UUID.randomUUID())).andExpect(status().isNotFound());
        assertThat(counted()).as("a person who does not exist").isEqualTo(4);
        whileTheDatabaseRefuses("tenancy", "true", () -> tenancy(someone(), someone()).andExpect(status().is5xxServerError()));
        assertThat(counted()).as("the program fails").isEqualTo(6);
        tenancy(someone(), someone()).andExpect(status().isCreated());
        assertThat(counted()).as("saved").isEqualTo(8);
        assertThat(records()).containsExactly(admin.person().getId().toString());
    }

    /** All five endpoints that can invite a person count before they answer. */
    @Test
    void everyScreenCountsBeforeItsAnswer() throws Exception {
        String today = BusinessTime.today(clock).toString();
        tenancy(someone()).andExpect(status().isCreated());
        String tenancy = owner.queryForObject("select id::text from tenancy where flat_id = ?::uuid", String.class, flat);
        String url = "/api/v1/flats/" + flat;
        long version = flats.flatVersion(admin, flat);
        long tenancyVersion = owner.queryForObject("select version from tenancy where id = ?::uuid", Long.class, tenancy);
        String one = "{\"person\":" + taken();
        int count = counted();
        flats.post(admin, url + "/owners", one + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":" + version + "}").andExpect(status().isConflict());
        assertThat(counted()).as("owner").isEqualTo(++count);
        flats.post(admin, url + "/transfer", "{\"date\":\"" + today + "\",\"newOwners\":[" + taken() + "],\"primaryIndex\":0,\"flatVersion\":" + version + "}").andExpect(status().isConflict());
        assertThat(counted()).as("transfer").isEqualTo(++count);
        flats.post(admin, url + "/tenancy/" + tenancy + "/tenants", one + ",\"movedInOn\":\"" + today + "\",\"version\":" + tenancyVersion + "}").andExpect(status().isConflict());
        assertThat(counted()).as("co-tenant").isEqualTo(++count);
        flats.post(admin, url + "/family", one + ",\"household\":\"OWNER\",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isConflict());
        assertThat(counted()).as("family").isEqualTo(++count);
        assertThat(records()).hasSize(4);
    }

    /** A transaction inside the request holds the connection until its own end: counted after that one, once. */
    @Test
    void insideAnotherTransactionItCountsAfterTheEndOfThatOne() {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        SocietyContext.runAs(admin.society().getId(), () -> limit.countingWhatWasLookedAt(() -> {
            tx.executeWithoutResult(around -> {
                limit.countingWhatWasLookedAt(() -> {
                    tx.executeWithoutResult(s -> limit.takeOnFlat(user(admin)));
                    tx.executeWithoutResult(s -> limit.takeOnFlat(user(admin)));
                    return null;
                });
                assertThat(counted()).as("not before the end").isZero();
                around.setRollbackOnly();
            });
            return null;
        }));
        assertThat(counted()).isEqualTo(2);
    }

    /** Where it could not count after the connection is back it does not begin: no number is looked at, so none is missing. */
    @Test
    void outsideItsPlaceItRefusesToBegin() {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        SocietyContext.runAs(admin.society().getId(), () -> {
            assertThatThrownBy(() -> tx.executeWithoutResult(around -> limit.countingWhatWasLookedAt(() -> null))).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> tx.executeWithoutResult(around -> limit.takeOnFlat(user(admin)))).isInstanceOf(IllegalStateException.class);
        });
        assertThat(counted()).isZero();
    }

    /** The database fails at the moment of the count: the answer stays the refusal, nothing is half written, and the next request counts again. */
    @Test
    void whenTheCountCannotBeWrittenTheAnswerStaysTheSame() throws Exception {
        whileTheDatabaseRefuses("audit_log", "new.action = 'ADMIN_ACTION_REFUSED'",
                () -> tenancy(someone(), someone(), taken()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_IN_USE")));
        assertThat(counted()).isZero();
        assertThat(records()).isEmpty();
        tenancy(someone(), taken()).andExpect(status().isConflict());
        assertThat(counted()).isEqualTo(2);
        assertThat(records()).hasSize(1);
    }
}
