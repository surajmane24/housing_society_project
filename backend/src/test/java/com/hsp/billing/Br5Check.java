package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * QA (tester): BR-5 and BR-4 for one flat, worked out from the DOCUMENTS only (opening balance rows, bills, the waiver table, payments) and
 * compared with the account the API shows. It does not read the ledger tables, so it cannot agree with a wrong ledger by construction.
 */
final class Br5Check {

    private Br5Check() {}

    private static BigDecimal sql(JdbcTemplate owner, String q, UUID flat) {
        return owner.queryForObject(q, BigDecimal.class, flat);
    }

    static void check(JdbcTemplate owner, String accountJson, String flat, String step) {
        UUID f = UUID.fromString(flat);
        BigDecimal openDues = sql(owner, "select coalesce(sum(amount),0) from opening_balance where flat_id = ? and kind = 'DUES' and deleted_at is null", f);
        BigDecimal openAdv = sql(owner, "select coalesce(sum(amount),0) from opening_balance where flat_id = ? and kind = 'ADVANCE' and deleted_at is null", f);
        BigDecimal bills = sql(owner, "select coalesce(sum(total),0) from bill where flat_id = ? and status = 'ISSUED' and deleted_at is null", f);
        BigDecimal waived = sql(owner, "select coalesce(sum(w.amount),0) from late_fee_waiver w join bill b on b.id = w.bill_id where b.flat_id = ? and b.status = 'ISSUED' and w.deleted_at is null", f);
        BigDecimal paid = sql(owner, "select coalesce(sum(amount),0) from payment where flat_id = ? and status = 'RECORDED' and deleted_at is null", f);
        BigDecimal expected = openDues.subtract(openAdv).add(bills).subtract(waived).subtract(paid);
        BigDecimal dues = new BigDecimal(JsonPath.read(accountJson, "$.totalDues").toString());
        BigDecimal advance = new BigDecimal(JsonPath.read(accountJson, "$.advance").toString());
        assertThat(dues.subtract(advance)).as("BR-5 after " + step + ", flat " + flat).isEqualByComparingTo(expected);
        assertThat(dues.signum()).as("dues of " + step).isGreaterThanOrEqualTo(0);
        assertThat(advance.signum()).as("advance of " + step).isGreaterThanOrEqualTo(0);
        assertThat(dues.signum() == 0 || advance.signum() == 0).as("BR-4: no advance and dues together after " + step).isTrue();
    }
}
