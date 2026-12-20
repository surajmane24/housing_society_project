package com.hsp.billing;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test data of F-005, written as the table owner: one flat with a bill, a payment, an opening balance and the ledger rows. */
public final class PaymentsTestData {

    private PaymentsTestData() {}

    /** The ids of what {@link #seed} wrote. */
    public record Seeded(UUID bill, UUID flat, UUID wing, UUID payment, UUID openingSetup, UUID openingBalance, UUID due, UUID credit, UUID allocation) {}

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    /** @param number the bill number and the receipt number in year; must be new in the society */
    public static Seeded seed(JdbcTemplate owner, UUID society, UUID memberId, int number) {
        LocalDate month = LocalDate.now().withDayOfMonth(1);
        UUID bill = BillingTestData.insertBill(owner, society, month, "2026-27", number);
        UUID flat = owner.queryForObject("select flat_id from bill where id = ?", UUID.class, bill);
        UUID wing = owner.queryForObject("select wing_id from bill where id = ?", UUID.class, bill);
        UUID payment = UUID.randomUUID();
        owner.update("insert into payment (id, society_id, " + AUDIT + ", flat_id, wing_id, flat_label, amount, mode, received_on, receipt_date, financial_year, number_in_year,"
                + " receipt_number, reference, received_from, recorded_by_member_id, recorded_by_name, society_name, request_key, request_hash)"
                + " values (?, ?, " + NOW + ", ?, ?, 'T-1', 200.00, 'UPI', (now() at time zone 'Asia/Kolkata')::date, (now() at time zone 'Asia/Kolkata')::date, '2026-27', ?, ?, 'REF123456', 'Payer', ?, 'Recorder', 'Society', ?, ?)",
                payment, society, flat, wing, number, "R/2026-27/" + String.format("%06d", number), memberId, UUID.randomUUID(), "0".repeat(64));
        UUID setup = UUID.randomUUID();
        owner.update("insert into opening_balance_setup (id, society_id, " + AUDIT + ", as_on) values (?, ?, " + NOW + ", date '2026-03-31')", setup, society);
        UUID opening = UUID.randomUUID();
        owner.update("insert into opening_balance (id, society_id, " + AUDIT + ", flat_id, kind, amount) values (?, ?, " + NOW + ", ?, 'DUES', 100.00)", opening, society, flat);
        UUID due = UUID.randomUUID();
        owner.update("delete from flat_due where bill_id = ?", bill);
        owner.update("insert into flat_due (id, society_id, " + AUDIT + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding)"
                + " values (?, ?, " + NOW + ", ?, 'BILL', ?, ?, (now() at time zone 'Asia/Kolkata')::date, 500.00, 500.00)", due, society, flat, bill, "2026-27/" + String.format("%06d", number));
        UUID credit = UUID.randomUUID();
        owner.update("insert into flat_credit (id, society_id, " + AUDIT + ", flat_id, kind, payment_id, receipt_number, received_on, amount, remaining)"
                + " values (?, ?, " + NOW + ", ?, 'PAYMENT', ?, ?, (now() at time zone 'Asia/Kolkata')::date, 200.00, 200.00)", credit, society, flat, payment, "R/2026-27/" + String.format("%06d", number));
        UUID allocation = UUID.randomUUID();
        owner.update("update flat_due set charges_paid = 50.00, outstanding = 450.00 where id = ?", due);
        owner.update("update flat_credit set used = 50.00, remaining = 150.00 where id = ?", credit);
        owner.update("insert into money_allocation (id, society_id, " + AUDIT + ", flat_id, credit_id, due_id, payment_id, bill_id, part, origin, amount)"
                + " values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, 'CHARGES', 'PAYMENT', 50.00)", allocation, society, flat, credit, due, payment, bill);
        return new Seeded(bill, flat, wing, payment, setup, opening, due, credit, allocation);
    }
}
