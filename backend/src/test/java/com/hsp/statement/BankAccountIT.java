package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** F-012.1 T-2: bank accounts (AC-1.1 to AC-1.3, AC-11.1 for an id of another society, AC-11.6). Each test makes its own society. */
class BankAccountIT extends AbstractIntegrationTest {

    private static final String API = "/api/v1/bank-accounts";

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    private LoggedIn treasurer() {
        return login.active(Set.of(Role.TREASURER));
    }

    private ResultActions send(LoggedIn who, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions add(LoggedIn who, String name, String last4) throws Exception {
        return send(who, post(API), "{\"name\":\"" + name + "\",\"last4\":\"" + last4 + "\"}");
    }

    private String added(LoggedIn who, String name) throws Exception {
        return JsonPath.read(add(who, name, "4321").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions change(LoggedIn who, String id, String name, boolean active, long version) throws Exception {
        return send(who, put(API + "/" + id), "{\"name\":\"" + name + "\",\"last4\":\"4321\",\"active\":" + active + ",\"version\":" + version + "}");
    }

    private ResultActions list(LoggedIn who) throws Exception {
        return mvc.perform(get(API).header("Authorization", who.bearer())).andExpect(status().isOk());
    }

    @Test
    void anAccountHasAShortNameAndFourDigits() throws Exception {
        LoggedIn who = treasurer();
        add(who, "\u00a0 Saraswat current ", "0042").andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Saraswat current")).andExpect(jsonPath("$.last4").value("0042"))
                .andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.hasLayout").value(false)).andExpect(jsonPath("$.statements").value(0)).andExpect(jsonPath("$.version").value(0));
        for (String bad : List.of("", " ", "x", "n".repeat(41), "=cmd", "a\\u0000b", "a\\u202eb", "a\\nb")) {
            add(who, bad, "4321").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='name')]").exists());
        }
        for (String bad : List.of("", "123", "12345", "12a4", " 1234", "1e10", "-123", "\u0967\u0968\u0969\u096a", "1234\\n")) {
            add(who, "Savings", bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("last4"));
        }
        send(who, post(API), "{}").andExpect(status().isBadRequest());
        list(who).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void aNameIsUsedOnceIgnoringCapitalsAndIsFreeAfterTheDelete() throws Exception {
        LoggedIn who = treasurer();
        String id = added(who, "Saraswat current");
        add(who, "SARASWAT Current", "1111").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_NAME_USED")).andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        change(who, added(who, "Savings"), "saraswat CURRENT", true, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_NAME_USED"));
        added(treasurer(), "Saraswat current"); // another society
        mvc.perform(delete(API + "/" + id + "?version=0").header("Authorization", who.bearer())).andExpect(status().isNoContent());
        added(who, "saraswat current");
    }

    @Test
    void anAccountWithAStatementIsOnlySwitchedOff() throws Exception {
        LoggedIn who = treasurer();
        String id = added(who, "Current");
        added(who, "Zero");
        StatementTestData.statement(owner, who, UUID.fromString(id), Instant.now());
        mvc.perform(delete(API + "/" + id + "?version=0").header("Authorization", who.bearer())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_HAS_STATEMENTS"));
        change(who, id, "Current", false, 0).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.statements").value(1)).andExpect(jsonPath("$.version").value(1));
        list(who).andExpect(jsonPath("$.items[0].name").value("Zero")).andExpect(jsonPath("$.items[1].name").value("Current")).andExpect(jsonPath("$.items[1].statements").value(1));
        change(who, id, "Current 2", true, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        mvc.perform(delete(API + "/" + id).header("Authorization", who.bearer())).andExpect(status().isBadRequest());
    }

    @Test
    void aSocietyHasAtMostTwenty() throws Exception {
        LoggedIn who = treasurer();
        for (int i = 1; i <= 20; i++) {
            StatementTestData.account(owner, who.society().getId(), "Account " + i);
        }
        add(who, "One more", "4321").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BANK_ACCOUNT_LIMIT")).andExpect(jsonPath("$.most").value(20))
                .andExpect(jsonPath("$.detail").value("A society can have at most 20 bank accounts."));
    }

    @Test
    void anAccountOfAnotherSocietyDoesNotExist() throws Exception {
        String foreign = added(treasurer(), "Current");
        LoggedIn who = treasurer();
        change(who, foreign, "Mine", true, 0).andExpect(status().isNotFound());
        mvc.perform(delete(API + "/" + foreign + "?version=0").header("Authorization", who.bearer())).andExpect(status().isNotFound());
        list(who).andExpect(jsonPath("$.items.length()").value(0));
    }

    /** The names of the changed fields and nothing else: no account name, no digits. */
    @Test
    void theAuditNamesTheFieldsOnly() throws Exception {
        LoggedIn who = treasurer();
        String id = added(who, "Current");
        change(who, id, "Current", true, 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0)); // nothing changed, no row
        change(who, id, "Other name", false, 0).andExpect(status().isOk());
        mvc.perform(delete(API + "/" + id + "?version=1").header("Authorization", who.bearer())).andExpect(status().isNoContent());
        assertThat(owner.queryForList("select detail::text from audit_log where action = 'BANK_ACCOUNT_CHANGED' and target_id = ? order by occurred_at", String.class, UUID.fromString(id)))
                .hasSize(3).noneMatch(d -> d.contains("Current") || d.contains("Other") || d.contains("4321")).element(1).asString().contains("name", "active");
    }
}
