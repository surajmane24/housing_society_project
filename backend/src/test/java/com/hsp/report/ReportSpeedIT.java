package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.spreadsheet.HarmlessCellsCheck;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.FinancialYear;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-012 AC-3.13, AC-7.9, N-1, N-2: 2,000 flats with 24 bills each, 50,000 payments in one year, 20,000 expenses and 50,000 complaints; every part of the dashboard
 * and each report within 3 seconds, for this month, for a full month of last year and for the full year. The figures are in the log and in the dev notes.
 */
class ReportSpeedIT extends ReportSupport {

    private static final int LIMIT = 3_000;
    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    private static void say(String what, long ms) {
        System.out.println("ReportSpeedIT: " + what + " " + ms + " ms");
    }

    /** The first call, as a person meets it. */
    private ResultActions within3s(String path, Object... query) throws Exception {
        String what = path.substring("/api/v1/".length()) + java.util.Arrays.toString(query);
        long t = System.nanoTime();
        ResultActions answer = call(admin, path, query).andExpect(status().isOk());
        long ms = (System.nanoTime() - t) / 1_000_000;
        say(what, ms);
        assertThat(ms).as(what).isLessThanOrEqualTo(LIMIT);
        return answer;
    }

    @Test
    void aLargeSociety() throws Exception {
        emptySociety();
        LocalDate today = BusinessTime.today(clock);
        YearMonth now = YearMonth.from(today);
        LocalDate lastYear = FinancialYear.firstDay(today).minusYears(1);
        long t = System.nanoTime();
        load(now, lastYear);
        say("(making the data)", (System.nanoTime() - t) / 1_000_000);

        YearMonth full = YearMonth.from(lastYear).plusMonths(7);
        within3s(COLLECTIONS).andExpect(jsonPath("$.billed.total").value("1000000.00")).andExpect(jsonPath("$.dues.total.flats").value(2000)).andExpect(jsonPath("$.dues.total.amount").value("12000000.00"));
        within3s(COLLECTIONS, "month", full).andExpect(jsonPath("$.billed.total").value("1000000.00")).andExpect(jsonPath("$.billed.outstanding").value("500000.00"));
        within3s(INCOME);
        within3s(INCOME, "month", full);
        within3s(COMPLAINTS);
        within3s(COMPLAINTS, "month", full);
        within3s(YEAR);
        within3s(YEAR, "financialYear", FinancialYear.of(lastYear)).andExpect(jsonPath("$.months.length()").value(12)).andExpect(jsonPath("$.total.billed").value("12000000.00"))
                .andExpect(jsonPath("$.total.received").value("5000500.00"));
        within3s(STATISTICS);
        within3s(STATISTICS, "financialYear", FinancialYear.of(lastYear)).andExpect(jsonPath("$.categories.length()").value(11));
        // the file of the dues list with all 2,000 flats (N-2: 10 s as Excel, 20 s as PDF)
        for (String format : new String[] {"xlsx", "pdf"}) {
            long start = System.nanoTime();
            int size = file(admin, "HSP-dues-", DUES_FILE, format).length;
            long ms = (System.nanoTime() - start) / 1_000_000;
            say("dues file " + format + ", 2000 flats, " + size + " bytes", ms);
            assertThat(ms).as(format).isLessThanOrEqualTo("pdf".equals(format) ? 20_000 : 10_000);
        }
        // N-2, AC-10.5: the largest files that can be made, and one row more
        listFile("payments", PAYMENTS_FILE, 50_000, 60_000, "PAYMENT_ROWS", "receivedFrom", lastYear, "receivedTo", lastYear.plusYears(1).minusDays(1));
        owner.update("update expense set expense_date = ?::date + (abs(hashtext(id::text)) % 365) where society_id = ?", lastYear, societyId());
        listFile("expenses", EXPENSES_FILE, 20_000, 30_000, "EXPENSE_ROWS", "financialYear", FinancialYear.of(lastYear));
        // the lists whose summary is the same method
        within3s("/api/v1/bills", "billDateFrom", full.atDay(1), "billDateTo", full.atEndOfMonth());
        within3s("/api/v1/payments", "receivedFrom", lastYear, "receivedTo", lastYear.plusYears(1).minusDays(1)).andExpect(jsonPath("$.liveCount").value(50_000));
        within3s("/api/v1/expenses", "financialYear", FinancialYear.of(lastYear));
    }

    private void listFile(String name, String path, int rows, int limitMs, String reason, Object... period) throws Exception {
        long start = System.nanoTime();
        byte[] xlsx = file(admin, "HSP-" + name + "-", path, "xlsx", period);
        long ms = (System.nanoTime() - start) / 1_000_000;
        say(name + " file, " + rows + " rows, " + xlsx.length + " bytes", ms);
        assertThat(ms).as(name).isLessThanOrEqualTo(limitMs);
        assertThat(exports().getLast()).contains("\"rows\": " + rows);
        BigDecimal total = new BigDecimal("100.01").multiply(BigDecimal.valueOf(rows));
        assertThat(HarmlessCellsCheck.rows(xlsx).stream().filter(r -> !r.isEmpty() && String.valueOf(r.getFirst()).startsWith("Total of " + rows + " "))).singleElement()
                .satisfies(r -> assertThat(r).anySatisfy(v -> assertThat(v).isInstanceOfSatisfying(BigDecimal.class, sum -> assertThat(sum).isEqualByComparingTo(total))));
        String table = name.substring(0, name.length() - 1);
        List<String> columns = owner.queryForList("select column_name from information_schema.columns where table_schema = 'public' and table_name = ? and is_generated = 'NEVER' order by ordinal_position",
                String.class, table);
        String copied = columns.stream().map(c -> switch (c) {
            case "id" -> "?";
            case "request_key" -> "gen_random_uuid()";
            case "number_in_year" -> "900001";
            case "receipt_number" -> "'R/2010-11/900001'";
            default -> c;
        }).collect(Collectors.joining(", "));
        UUID oneMore = UUID.randomUUID();
        owner.update("insert into " + table + " (" + String.join(", ", columns) + ") select " + copied + " from " + table + " where society_id = ? limit 1", oneMore, societyId());
        List<Object> asked = new ArrayList<>(List.of(period));
        asked.addAll(List.of("format", "xlsx"));
        call(admin, path, asked.toArray()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EXPORT_TOO_LARGE")).andExpect(jsonPath("$.reason").value(reason))
                .andExpect(jsonPath("$.limit").value(rows)).andExpect(jsonPath("$.detail").value("Too many rows. Please choose a shorter period or more filters."));
        owner.update("delete from " + table + " where id = ?", oneMore);
    }

    /** 24 billing months up to {@code now}; the payments in the year that starts on {@code lastYear}; expenses and complaints over the 24 months. */
    private void load(YearMonth now, LocalDate lastYear) {
        UUID society = societyId();
        UUID me = admin.member().getId();
        UUID wing = UUID.randomUUID();
        LocalDate first = now.minusMonths(23).atDay(1);
        owner.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", 'SP')", wing, society);
        owner.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here)"
                + " select gen_random_uuid(), ?, " + NOW + ", ?, g::text, g % 40, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, 2000) g", society, wing);
        owner.update("insert into bill_run (id, society_id, " + AUDIT + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)"
                + " select gen_random_uuid(), ?, " + NOW + ", (?::date + (g || ' month')::interval)::date, 'SYSTEM', now(), now(), 'DONE', 2000, 1000000 from generate_series(0, 23) g", society, first);
        owner.update("insert into bill (id, society_id, " + AUDIT + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year,"
                + " number_in_year, bill_number, bill_date, due_date, billed_to, total)"
                + " select gen_random_uuid(), ?, " + NOW + ", x.run_id, x.flat_id, ?, 'SP-' || x.number, 'RESIDENTIAL', 850.00, 'CARPET', x.billing_month, '2010-11', x.n,"
                + " '2010-11/' || lpad(x.n::text, 6, '0'), x.billing_month, x.billing_month + 15, ARRAY['Asha Rao']::varchar[], 500.00"
                + " from (select r.id as run_id, f.id as flat_id, f.number, r.billing_month, row_number() over (order by r.billing_month, f.number)::int as n"
                + " from flat f join bill_run r on r.society_id = f.society_id where f.society_id = ?) x", society, wing, society);
        // every flat has paid every second bill
        owner.update("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, bill_id, bill_number, due_date, charges, charges_paid, outstanding)"
                + " select gen_random_uuid(), ?, " + NOW + ", x.flat_id, 'BILL', x.id, x.bill_number, x.due_date, 500.00, x.paid, 500.00 - x.paid"
                + " from (select b.*, case when (f.number::int + extract(month from b.billing_month)::int) % 2 = 0 then 500.00 else 0 end as paid from bill b join flat f on f.id = b.flat_id where b.society_id = ?) x",
                society, society);
        owner.update("insert into payment (id, society_id, " + AUDIT + ", flat_id, wing_id, flat_label, amount, mode, received_on, receipt_date, financial_year, number_in_year,"
                + " receipt_number, received_from, recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash)"
                + " select gen_random_uuid(), ?, " + NOW + ", f.id, ?, 'SP-' || f.number, 100.01, 'CASH', ?::date + (i % 365), ?::date + (i % 365), '2010-11', i, 'R/2010-11/' || lpad(i::text, 6, '0'),"
                + " 'Payer', ?, 'Recorder', 'Society', gen_random_uuid(), repeat('0', 64) from generate_series(1, 50000) i join flat f on f.society_id = ? and f.number = (1 + i % 2000)::text",
                society, wing, lastYear, lastYear, me, society);
        owner.update("insert into expense (id, society_id, " + AUDIT + ", expense_date, category, vendor, amount, description, status, entered_by_member_id, entered_at, request_key, request_hash)"
                + " select gen_random_uuid(), ?, " + NOW + ", current_date - (i % 700), (array['ELECTRICITY','WATER','SECURITY','LIFT','OTHER'])[1 + i % 5], 'Vendor ' || i, 100.01, 'Work number ' || i,"
                + " 'RECORDED', ?, now(), gen_random_uuid(), repeat('0', 64) from generate_series(1, 20000) i", society, me);
        owner.update("insert into complaint (id, society_id, " + AUDIT + ", number, category, about, title, description, status, closed_how, closed_at, resolved_at, raised_by_member_id, raised_at,"
                + " answer_by, solve_from, solve_by, last_public_at, rating_stars, rated_at, request_key, request_hash)"
                + " select gen_random_uuid(), ?, " + NOW + ", c.i, (array['LIFT','WATER_PLUMBING','ELECTRICITY','PARKING','OTHER'])[1 + c.i % 5], 'COMMON_AREA', 'Lift stops number ' || c.i,"
                + " rpad('It stops between two floors.', 50 + c.i % 351, ' again'), case when c.live then 'OPEN' else 'CLOSED' end, case when not c.live then c.how end,"
                + " case when not c.live then c.raised + interval '3 days' end, case when not c.live and c.how <> 'WITHDRAWN' then c.raised + interval '2 days' end, ?, c.raised, c.raised + interval '4 hours',"
                + " c.raised, c.raised + interval '30 days', c.raised, case when not c.live and c.how <> 'WITHDRAWN' and c.i % 2 = 0 then 1 + c.i % 5 end,"
                + " case when not c.live and c.how <> 'WITHDRAWN' and c.i % 2 = 0 then c.raised + interval '4 days' end, gen_random_uuid(), repeat('0', 64)"
                + " from (select i, i > 45000 as live, now() - make_interval(mins => (50000 - i) * 20) as raised, (array['CONFIRMED','AUTO','WITHDRAWN'])[1 + i % 3] as how from generate_series(1, 50000) i) c",
                society, me);
        for (String table : new String[] {"bill", "flat_due", "payment", "expense", "complaint"}) {
            assertThat(owner.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, society)).as(table)
                    .isEqualTo(switch (table) {
                        case "bill", "flat_due" -> 48_000;
                        case "expense" -> 20_000;
                        default -> 50_000;
                    });
            owner.execute("analyze " + table); // as a running database has it; a fresh load has none
        }
    }
}
