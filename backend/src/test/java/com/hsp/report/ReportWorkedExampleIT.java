package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.PaymentsApi;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.JvmTimeZone;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** F-012 AC-4.11 (the worked example of F-005 4.1, flat A-302 alone) and AC-5.7 (the example of F-007), on a computer in UTC. */
class ReportWorkedExampleIT extends ReportSupport {

    @RegisterExtension
    static final JvmTimeZone ZONE = new JvmTimeZone("UTC");

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);

    private void month(YearMonth month, String billed, String received) throws Exception {
        String c = json(COLLECTIONS, "month", month);
        assertThat(List.of(text(c, "$.billed.total"), text(c, "$.received.amount"))).as("%s", month).containsExactly(billed, received);
    }

    @Test
    void flatA302() throws Exception {
        society("A", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        String flat = flats.get(0);
        openings(LocalDate.of(2026, 11, 30), opening(flat, "1500.00", null));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2026, 12, 10));
        pay(flat, "2000.00", "UPI0000001");
        day(LocalDate.of(2026, 12, 12));
        String cheque = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, "5000.00", "CHEQUE", LocalDate.of(2026, 12, 12), null, "000321", LocalDate.of(2026, 12, 12), "State Bank", "Asha Patil", null))
                .andExpect(status().isCreated()), "$.payment.id");
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
        day(LocalDate.of(2027, 1, 2));
        month(DEC, "3837.50", "7000.00"); // the cheque is still good
        day(LocalDate.of(2027, 1, 5));
        reverse(cheque);
        month(DEC, "3837.50", "2000.00"); // AC-4.5: lower from that moment
        day(LocalDate.of(2027, 1, 20));
        pay(flat, "4000.00", "UPI0000002");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);

        month(DEC, "3837.50", "2000.00");
        month(JAN, "3837.50", "4000.00");
        month(FEB, "3891.12", "0.00");
        String year = json(YEAR);
        assertThat(text(year, "$.financialYear")).isEqualTo("2026-27");
        assertThat(text(year, "$.total.billed")).isEqualTo("11566.12");
        assertThat(text(year, "$.total.received")).isEqualTo("6000.00");
        for (String answer : List.of(year, json(COLLECTIONS))) {
            assertThat(List.of(text(answer, "$.dues.total.amount"), text(answer, "$.dues.total.flats"))).containsExactly("7066.12", "1");
            assertThat(List.of(text(answer, "$.dues.overdue.amount"), text(answer, "$.dues.overdue.flats"))).containsExactly("3175.00", "1");
            assertThat(List.of(text(answer, "$.dues.advance.amount"), text(answer, "$.dues.advance.flats"))).containsExactly("0.00", "0");
        }
    }

    @Test
    void incomeAndExpensesOfDecember() throws Exception {
        society("B", 1, "3837.50", LocalDate.of(2026, 12, 23), DEC, OFF);
        pay(flats.get(0), "2000.00", "UPI0000001");
        expense(LocalDate.of(2026, 12, 20), "SECURITY", "45000.00", "RECORDED", null);
        expense(LocalDate.of(2026, 12, 1), "ELECTRICITY", "18450.75", "RECORDED", null);
        expense(LocalDate.of(2026, 12, 10), "REPAIRS_MAINTENANCE", "12500.00", "WAITING_APPROVAL", colleague(Role.SOCIETY_ADMIN));
        String e = json(INCOME);
        assertThat(text(e, "$.month")).isEqualTo("2026-12");
        assertThat(text(e, "$.spent.amount")).isEqualTo("63450.75");
        assertThat((List<String>) at(e, "$.byCategory[*].category")).containsExactly("ELECTRICITY", "SECURITY");
        assertThat((List<String>) at(e, "$.byCategory[*].amount")).containsExactly("18450.75", "45000.00");
        assertThat(List.of(text(e, "$.waiting.count"), text(e, "$.waiting.amount"))).containsExactly("1", "12500.00");
        assertThat(text(e, "$.received")).isEqualTo("2000.00");
        assertThat(text(e, "$.receivedMinusSpent")).isEqualTo("-61450.75");
    }
}
