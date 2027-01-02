package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.ReferenceKey;
import com.hsp.billing.service.ReferenceKeyTest;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-012.1 T-25 (design 16.9): one rule for references in the database and in Java, and the question of the payment form (F-005, AC-3.6) that uses it. */
class ReferenceKeyIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    /** The application's own connection: no owner's right, and the row level security holds. */
    @Autowired JdbcTemplate application;
    private final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void oneRuleInTheDatabaseAndInJava() {
        ReferenceKeyTest.KEYS.forEach((reference, key) -> {
            assertThat(application.queryForObject("select hsp_reference_key(?)", String.class, reference)).as(reference).isEqualTo(key);
            assertThat(ReferenceKey.key(reference)).as(reference).isEqualTo(key);
        });
        assertThat(application.queryForObject("select hsp_reference_key(null)", String.class)).isNull();
    }

    /** Nobody can write a key. {@code MigrationStepIT} shows on a filled database that its index is used. */
    @Test
    void theKeyBelongsToTheDatabase() {
        assertThat(owner.queryForList("select table_name || '.' || column_name from information_schema.columns where column_name = 'reference_key' and is_generated = 'ALWAYS' order by 1", String.class))
                .containsExactly("payment.reference_key", "statement_line.reference_key");
        assertThatThrownBy(() -> owner.update("update payment set reference_key = 'X'")).isInstanceOf(DataAccessException.class).hasStackTraceContaining("can only be updated to DEFAULT");
    }

    /** F-005: it only asks more often. The same comes before what is only alike, then the lowest receipt number. */
    @Test
    void theFormAsksAlsoForZerosAndForAnotherPrefix() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String wing = api.wing(admin, "RK");
        String one = api.flat(admin, wing, "1");
        String two = api.flat(admin, wing, "2");
        String three = api.flat(admin, wing, "3");
        api.pay(admin, PaymentsApi.upi(one, "100.00", "UTR634600000101")).andExpect(status().isCreated());
        api.pay(admin, confirmed(PaymentsApi.upi(two, "100.00", "634600000101"))).andExpect(status().isCreated());
        api.pay(admin, confirmed(PaymentsApi.upi(three, "100.00", "0634600000101"))).andExpect(status().isCreated());

        asks(api, admin, one, "0000634600000101", "RK-2");
        asks(api, admin, one, "UTR0634600000101", "RK-1");
        asks(api, admin, one, "NEFT634600000101", "RK-1");
        api.pay(admin, PaymentsApi.upi(one, "1.00", "634600000102")).andExpect(status().isCreated());
        assertThat(owner.queryForList("select reference from payment where society_id = ? order by number_in_year", String.class, admin.society().getId())).as("kept as they were typed")
                .containsExactly("UTR634600000101", "634600000101", "0634600000101", "0000634600000101", "UTR0634600000101", "NEFT634600000101", "634600000102");
    }

    private static String confirmed(String form) {
        return form.replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true");
    }

    private void asks(PaymentsApi api, LoggedIn who, String flat, String reference, String usedBy) throws Exception {
        String form = PaymentsApi.upi(flat, "50.00", reference);
        api.pay(who, form).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_USED")).andExpect(jsonPath("$.flatLabel").value(usedBy))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());
        api.pay(who, confirmed(form)).andExpect(status().isCreated());
    }
}
