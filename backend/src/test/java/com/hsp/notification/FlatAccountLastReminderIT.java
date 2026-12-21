package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * AC-13.6 (design 5.12): the flat account (F-005 E5) shows "Last reminder" = when and how many people, from the newest Dues reminder
 * request of that flat that reached somebody. The requests are written directly here: the real ones come with slice E.
 */
class FlatAccountLastReminderIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    final JdbcTemplate owner = OwnerJdbc.template();

    private void request(UUID society, UUID flat, String type, String key, String status, Integer recipients, Instant createdAt) {
        owner.update("insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, type, request_key, priority, flat_id, "
                + "recipient_rule, not_before, status, recipient_count, processed_at) values (?, ?, ?, 'test', ?, 'test', ?, ?, 'NORMAL', ?, "
                + "'{\"kind\":\"PERSONS\"}'::jsonb, ?, ?, ?, ?)", UUID.randomUUID(), society, java.sql.Timestamp.from(createdAt), java.sql.Timestamp.from(createdAt),
                type, key, flat, java.sql.Timestamp.from(createdAt), status, recipients, "PENDING".equals(status) ? null : java.sql.Timestamp.from(createdAt));
    }

    @Test
    void lastReminderOnFlatAccount() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("LR-1");
        UUID other = w.flat("LR-2");
        String path = "/api/v1/flat-accounts/" + flat;
        // none yet: the field is empty
        w.api.get(w.admin, path).andExpect(status().isOk()).andExpect(jsonPath("$.lastReminder").doesNotExist());
        Instant now = Instant.now();
        request(w.society, flat, "DUES_REMINDER", "flat:a:1", "DONE", 2, now.minusSeconds(7200));
        request(w.society, flat, "DUES_OVERDUE", "flat:a:2", "DONE", 3, now.minusSeconds(3600));
        // not counted: nobody reached, still waiting, failed, another type, another flat
        request(w.society, flat, "DUES_REMINDER", "flat:a:3", "DONE", 0, now.minusSeconds(600));
        request(w.society, flat, "DUES_REMINDER", "flat:a:4", "PENDING", null, now.minusSeconds(300));
        request(w.society, flat, "BILL_ISSUED", "bill:a:5", "DONE", 4, now.minusSeconds(100));
        request(w.society, other, "DUES_REMINDER", "flat:b:6", "DONE", 9, now.minusSeconds(50));
        String body = w.api.get(w.admin, path).andExpect(jsonPath("$.lastReminder.recipients").value(3)).andReturn().getResponse().getContentAsString();
        Instant at = Instant.parse(com.jayway.jsonpath.JsonPath.read(body, "$.lastReminder.at"));
        assertThat(at).isBetween(now.minusSeconds(3601), now.minusSeconds(3599));
        // nothing about the people: only the time and the number
        assertThat(com.jayway.jsonpath.JsonPath.<java.util.Map<String, Object>>read(body, "$.lastReminder")).containsOnlyKeys("at", "recipients");
        w.api.get(w.admin, "/api/v1/flat-accounts/" + other).andExpect(jsonPath("$.lastReminder.recipients").value(9));
        // the same rule for a Treasurer (DUES_VIEW); a resident cannot read the account at all
        LoggedIn treasurer = w.as(w.person("Tia Treasurer", Role.TREASURER));
        w.api.get(treasurer, path).andExpect(jsonPath("$.lastReminder.recipients").value(3));
        w.api.get(w.as(w.person("Rae Resident", Role.OWNER)), path).andExpect(status().isForbidden());
        // another society never sees it
        NotificationWorld w2 = new NotificationWorld(login, mvc);
        w2.api.get(w2.admin, path).andExpect(status().isNotFound());
    }
}
