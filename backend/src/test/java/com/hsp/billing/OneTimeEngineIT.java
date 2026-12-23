package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.*;
import com.hsp.billing.repository.*;
import com.hsp.billing.service.BillDraft;
import com.hsp.billing.service.BillDraft.LineDraft;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.ChargeService;
import com.hsp.billing.service.ChargeService.ChargeText;
import com.hsp.billing.service.ChargeService.IssueOrigin;
import com.hsp.billing.service.ChargeService.IssueRequest;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.entity.AreaBasis;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** F-006 T-1: the engine issues a one-time bill (no run, no month, one line, no late fee), its guards, and each new CHECK of V20. */
class OneTimeEngineIT extends TimeTravelSupport {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final LocalDate DUE = LocalDate.of(2027, 1, 7);
    private static final ChargeText TEXT = new ChargeText("Lift repair contribution", ChargeCategory.REPAIRS, "As decided in the SGM");

    @Autowired TransactionTemplate tx;
    @Autowired BillingLock lock;
    @Autowired ChargeService engine;
    @Autowired OneTimeChargeRepository charges;
    @Autowired BillRepository bills;
    @Autowired FlatDueRepository dues;

    @BeforeEach
    void world() throws Exception {
        society("OE", 1, "500.00", TODAY, YearMonth.of(2026, 12), OFF);
    }

    private <T> T locked(Supplier<T> body) {
        return SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> {
            lock.acquire();
            return body.get();
        }));
    }

    private UUID charge() {
        OneTimeCharge c = new OneTimeCharge();
        c.setTitle(TEXT.title());
        c.setCategory(TEXT.category());
        c.setDescription(TEXT.description());
        c.setMethod(ChargeMethod.FIXED_PER_FLAT);
        c.setRate(new BigDecimal("1662.50"));
        c.setAppliesTo(AppliesTo.ALL_FLATS);
        c.setChargeDate(TODAY);
        c.setDueDate(DUE);
        c.setFlatCount(1);
        c.setTotal(new BigDecimal("1662.50"));
        c.setIssuedAt(clock.instant());
        c.setIssuedByMemberId(admin.member().getId());
        c.setRequestKey(UUID.randomUUID());
        c.setRequestHash("a".repeat(64));
        return charges.saveAndFlush(c).getId();
    }

    private static LineDraft line(BillLineSource source) {
        return new LineDraft(null, TEXT.title(), ChargeMethod.FIXED_PER_FLAT, new BigDecimal("1662.50"), new BigDecimal("1.00"), new BigDecimal("1662.50"), source);
    }

    private BillDraft draft(BillDraft.LateFeeDraft lateFee, LineDraft... lines) {
        UUID flat = UUID.fromString(flats.get(0));
        UUID wing = owner.queryForObject("select wing_id from flat where id = ?", UUID.class, flat);
        return new BillDraft(flat, wing, "OE-1", FlatUse.RESIDENTIAL, new BigDecimal("850.00"), List.of("Asha Patil"), List.of(lines), lateFee);
    }

    private static IssueRequest oneTime(LocalDate month, ChargeText text, LateFeeSettings rule, BillDraft... drafts) {
        return new IssueRequest(BillKind.ONE_TIME, month, TODAY, DUE, "Pay by UPI", AreaBasis.CARPET, List.of(drafts), rule, text);
    }

    @Test
    void aChargeGivesABillWithoutRunAndMonthWithOneLineADueAndTheAdvanceUsed() throws Exception {
        pay(flats.get(0), "1000.00", "UPI0000ENG1");
        LateFeeSettings rule = new LateFeeSettings(LateFeeMethod.SIMPLE_INTEREST, new BigDecimal("12.00"), null, 0);
        UUID[] ids = locked(() -> {
            UUID charge = charge();
            return new UUID[] {charge, engine.issue(IssueOrigin.charge(charge), oneTime(null, TEXT, rule, draft(null, line(BillLineSource.ONE_TIME_CHARGE)))).getFirst().getId()};
        });
        Map<String, Object> b = owner.queryForMap("select * from bill where id = ?", ids[1]);
        assertThat(b).containsEntry("kind", "ONE_TIME").containsEntry("bill_run_id", null).containsEntry("billing_month", null).containsEntry("one_time_charge_id", ids[0])
                .containsEntry("title", "Lift repair contribution").containsEntry("charge_category", "REPAIRS").containsEntry("description", "As decided in the SGM")
                .containsEntry("note", "Pay by UPI").containsEntry("late_fee_method", "SIMPLE_INTEREST").containsEntry("bill_number", "2026-27/000001");
        List<Map<String, Object>> lines = owner.queryForList("select * from bill_line where bill_id = ?", ids[1]);
        assertThat(lines).hasSize(1);
        assertThat(lines.getFirst()).containsEntry("source", "ONE_TIME_CHARGE").containsEntry("charge_head_id", null).containsEntry("head_name", "Lift repair contribution")
                .containsEntry("method", "FIXED_PER_FLAT").containsEntry("quantity", new BigDecimal("1.00"));
        assertThat(owner.queryForObject("select outstanding from flat_due where bill_id = ?", BigDecimal.class, ids[1])).as("1,662.50 less the advance of 1,000.00").isEqualByComparingTo("662.50");
        locked(() -> {
            assertThat(bills.latestMonth(BillKind.MONTHLY)).as("a one-time bill moves no month").isEmpty();
            assertThat(bills.existsByKind(BillKind.MONTHLY)).isFalse();
            assertThat(bills.findByOneTimeChargeIdAndStatus(ids[0], BillStatus.ISSUED)).hasSize(1);
            assertThat(bills.chargeBills(ids[0])).singleElement().satisfies(r -> assertThat(r.getId()).isEqualTo(ids[1]));
            assertThat(bills.chargeCounts(List.of(ids[0]))).singleElement().satisfies(c -> {
                assertThat(c.getBills()).isEqualTo(1);
                assertThat(c.getStatus()).isEqualTo(BillStatus.ISSUED);
                assertThat(c.getTotal()).isEqualByComparingTo("1662.50");
            });
            assertThat(dues.outstandingOfCharge(ids[0], BillStatus.ISSUED)).isEqualByComparingTo("662.50");
            return null;
        });
        assertThat(owner.queryForObject("select count(*) from bill_run where society_id = ?", Long.class, admin.society().getId())).isZero();
    }

    /** AC-3.6: neither the engine nor the database accepts a late fee on a one-time bill. */
    @Test
    void noLateFeeOnOneTimeBill() {
        BillDraft.LateFeeDraft fee = new BillDraft.LateFeeDraft(new BigDecimal("50.00"), List.of());
        refused("late fee", IssueOrigin.charge(UUID.randomUUID()), oneTime(null, TEXT, null, draft(fee, line(BillLineSource.ONE_TIME_CHARGE))));
        UUID bill = issued();
        check("ck_bill_kind_shape", "update bill set late_fee_total = 10.00 where id = ?", bill);
    }

    @Test
    void everyGuardOfTheEngineRefusesAWrongShape() {
        IssueOrigin charge = IssueOrigin.charge(UUID.randomUUID());
        IssueOrigin run = IssueOrigin.run(UUID.randomUUID());
        BillDraft one = draft(null, line(BillLineSource.ONE_TIME_CHARGE));
        assertThatThrownBy(() -> new IssueOrigin(null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IssueOrigin(UUID.randomUUID(), UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        refused("needs its charge", run, oneTime(null, TEXT, null, one));
        refused("no billing month", charge, oneTime(LocalDate.of(2026, 12, 1), TEXT, null, one));
        refused("needs the text", charge, oneTime(null, null, null, one));
        refused("exactly one line", charge, oneTime(null, TEXT, null, draft(null)));
        refused("exactly one line", charge, oneTime(null, TEXT, null, draft(null, line(BillLineSource.ONE_TIME_CHARGE), line(BillLineSource.ONE_TIME_CHARGE))));
        refused("exactly one line", charge, oneTime(null, TEXT, null, draft(null, line(BillLineSource.PENALTY))));
        BillDraft head = draft(null, line(BillLineSource.CHARGE_HEAD));
        LocalDate dec = LocalDate.of(2026, 12, 1);
        refused("needs a bill run", charge, new IssueRequest(BillKind.MONTHLY, dec, TODAY, DUE, null, AreaBasis.CARPET, List.of(head)));
        refused("needs a billing month", run, new IssueRequest(BillKind.MONTHLY, null, TODAY, DUE, null, AreaBasis.CARPET, List.of(head)));
        refused("no text", run, new IssueRequest(BillKind.MONTHLY, dec, TODAY, DUE, null, AreaBasis.CARPET, List.of(head), null, TEXT));
        refused("charge heads", run, new IssueRequest(BillKind.MONTHLY, dec, TODAY, DUE, null, AreaBasis.CARPET, List.of(one)));
    }

    private void refused(String message, IssueOrigin origin, IssueRequest request) {
        assertThatThrownBy(() -> locked(() -> engine.issue(origin, request))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    private UUID issued() {
        return locked(() -> engine.issue(IssueOrigin.charge(charge()), oneTime(null, TEXT, null, draft(null, line(BillLineSource.ONE_TIME_CHARGE)))).getFirst().getId());
    }

    @Test
    void everyNewCheckOfTheDatabaseRefusesItsWrongRow() throws Exception {
        UUID bill = issued();
        run(YearMonth.of(2026, 12));
        UUID monthly = owner.queryForObject("select id from bill where society_id = ? and kind = 'MONTHLY'", UUID.class, admin.society().getId());
        UUID charge = owner.queryForObject("select one_time_charge_id from bill where id = ?", UUID.class, bill);
        // the shape of the two kinds
        check("ck_bill_kind_shape", "update bill set billing_month = date '2026-12-01' where id = ?", bill);
        check("ck_bill_kind_shape", "update bill b set bill_run_id = (select m.bill_run_id from bill m where m.society_id = b.society_id and m.kind = 'MONTHLY') where id = ?", bill);
        check("ck_bill_kind_shape", "update bill set title = null where id = ?", bill);
        check("ck_bill_kind_shape", "update bill set charge_category = null where id = ?", bill);
        check("ck_bill_kind_shape", "update bill set one_time_charge_id = null where id = ?", bill);
        check("ck_bill_kind_shape", "update bill set billing_month = null where id = ?", monthly);
        check("ck_bill_kind_shape", "update bill set bill_run_id = null where id = ?", monthly);
        check("ck_bill_kind_shape", "update bill set title = 'A title' where id = ?", monthly);
        check("ck_bill_title", "update bill set title = 'ab' where id = ?", bill);
        check("ck_bill_charge_category", "update bill set charge_category = 'BOOKING' where id = ?", bill);
        check("ck_bill_due", "update bill set due_date = bill_date + 61 where id = ?", bill);
        // the line
        check("ck_bill_line_basis", "update bill_line set method = 'PER_UNIT' where bill_id = ?", bill);
        check("ck_bill_line_basis", "update bill_line set rate = null where bill_id = ?", bill);
        check("ck_bill_line_basis", "update bill_line l set charge_head_id = (select h.id from charge_head h where h.society_id = l.society_id) where bill_id = ?", bill);
        check("ck_bill_line_basis", "update bill_line set source = 'FINE' where bill_id = ?", bill);
        check("ux_bill_line_one_time", "insert into bill_line (id, society_id, created_at, created_by, updated_at, updated_by, bill_id, line_no, source, head_name, method, rate, quantity, amount)"
                + " select gen_random_uuid(), society_id, created_at, created_by, updated_at, updated_by, bill_id, 2, source, head_name, method, rate, quantity, amount from bill_line where bill_id = ?", bill);
        // the charge
        check("ck_one_time_charge_title", "update one_time_charge set title = 'ab' where id = ?", charge);
        check("ck_one_time_charge_category", "update one_time_charge set category = 'BOOKING' where id = ?", charge);
        check("ck_one_time_charge_method", "update one_time_charge set method = 'PER_UNIT' where id = ?", charge);
        check("ck_one_time_charge_rate", "update one_time_charge set method = 'PER_SQFT', rate = 1000.01 where id = ?", charge);
        check("ck_one_time_charge_rate", "update one_time_charge set rate = 0.00 where id = ?", charge);
        check("ck_one_time_charge_applies_to", "update one_time_charge set applies_to = 'RENTED_FLATS' where id = ?", charge);
        check("ck_one_time_charge_due", "update one_time_charge set due_date = charge_date + 61 where id = ?", charge);
        check("ck_one_time_charge_due", "update one_time_charge set due_date = charge_date - 1 where id = ?", charge);
        check("ck_one_time_charge_counts", "update one_time_charge set flat_count = 0 where id = ?", charge);
        check("ck_one_time_charge_hash", "update one_time_charge set request_hash = 'abc' where id = ?", charge);
        check("ck_one_time_charge_cancel", "update one_time_charge set cancelled_at = now() where id = ?", charge);
        // the second guards behind the lock
        check("ux_one_time_charge_request", "insert into one_time_charge (id, society_id, created_at, created_by, updated_at, updated_by, title, category, method, rate, applies_to, charge_date, due_date, flat_count, total,"
                + " issued_at, issued_by_member_id, request_key, request_hash) select gen_random_uuid(), society_id, created_at, created_by, updated_at, updated_by, title, category, method, rate, applies_to, charge_date,"
                + " due_date, flat_count, total, issued_at, issued_by_member_id, request_key, request_hash from one_time_charge where id = ?", charge);
        check("ux_bill_charge_flat", "insert into bill (id, society_id, created_at, created_by, updated_at, updated_by, kind, one_time_charge_id, title, charge_category, flat_id, wing_id, flat_label, flat_use, area, area_basis,"
                + " financial_year, number_in_year, bill_number, bill_date, due_date, billed_to, total) select gen_random_uuid(), society_id, created_at, created_by, updated_at, updated_by, kind, one_time_charge_id, title,"
                + " charge_category, flat_id, wing_id, flat_label, flat_use, area, area_basis, financial_year, 900, '2026-27/000900', bill_date, due_date, billed_to, total from bill where id = ?", bill);
    }

    private void check(String constraint, String sql, UUID id) {
        assertThatThrownBy(() -> owner.update(sql, id)).as(sql).hasMessageContaining(constraint);
    }
}
