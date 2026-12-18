package com.hsp.billing;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test data for billing tests, written as the table owner (generation comes with its own tests). */
public final class BillingTestData {

    private BillingTestData() {}

    /** An active per-flat head with a rate from the 1st of the current month; returns its id. */
    public static UUID insertHead(JdbcTemplate owner, UUID society, String name, int order) {
        UUID id = UUID.randomUUID();
        owner.update("insert into charge_head (id, society_id, created_at, created_by, updated_at, updated_by, name, method, applies_to, display_order, active)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, 'FIXED_PER_FLAT', 'ALL_FLATS', ?, true)", id, society, name, order);
        owner.update("insert into charge_rate (id, society_id, created_at, created_by, updated_at, updated_by, charge_head_id, effective_from, residential_rate)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, date_trunc('month', now())::date, 500.00)", UUID.randomUUID(), society, id);
        return id;
    }

    /** A bill (with its run and one line of the given head when given) for a new flat; returns the bill id. */
    public static UUID insertBill(JdbcTemplate owner, UUID society, LocalDate month, String financialYear, int number) {
        return insertBill(owner, society, month, financialYear, number, null);
    }

    public static UUID insertBill(JdbcTemplate owner, UUID society, LocalDate month, String financialYear, int number, UUID headId) {
        UUID wing = UUID.randomUUID();
        UUID flat = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        UUID bill = UUID.randomUUID();
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        owner.update("insert into wing (id, society_id, " + audit + ", code) values (?, ?, " + now + ", ?)", wing, society, "T" + number + wing.toString().substring(0, 4));
        owner.update("insert into flat (id, society_id, " + audit + ", wing_id, number, floor, type, use, area, owner_lives_here) values (?, ?, " + now
                + ", ?, '1', 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true)", flat, society, wing);
        owner.update("insert into bill_run (id, society_id, " + audit + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total)"
                + " values (?, ?, " + now + ", ?, 'SYSTEM', now(), now(), 'DONE', 1, 500.00)", run, society, month);
        owner.update("insert into bill (id, society_id, " + audit + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month,"
                + " financial_year, number_in_year, bill_number, bill_date, due_date, billed_to, total)"
                + " values (?, ?, " + now + ", ?, ?, ?, 'T-1', 'RESIDENTIAL', 850.00, 'CARPET', ?, ?, ?, ?, ?, ?, ARRAY[]::varchar[], 500.00)",
                bill, society, run, flat, wing, month, financialYear, number, financialYear + "/" + String.format("%06d", number), month, month.plusDays(15));
        if (headId != null) {
            owner.update("insert into bill_line (id, society_id, " + audit + ", bill_id, line_no, source, charge_head_id, head_name, method, rate, quantity, amount)"
                    + " values (?, ?, " + now + ", ?, 1, 'CHARGE_HEAD', ?, 'Maintenance', 'FIXED_PER_FLAT', 500.00, 1.00, 500.00)", UUID.randomUUID(), society, bill, headId);
        }
        return bill;
    }
}
