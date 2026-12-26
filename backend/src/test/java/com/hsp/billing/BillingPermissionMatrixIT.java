package com.hsp.billing;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** F-004 AC-4.7, AC-14.7: every endpoint of design section 3, for every role, with valid bodies (the body is checked before the permission rule). */
class BillingPermissionMatrixIT extends AbstractPermissionMatrixIT {

    private static final String RATE = "{\"residentialRate\":\"1.00\",\"commercialRate\":null,\"unitRate\":null}";
    private static final String MONTH = YearMonth.now().toString();

    @Override
    protected List<Action> actions() {
        List<Action> all = new ArrayList<>();
        Permission manage = Permission.BILLING_MANAGE;
        String h = "/api/v1/charge-heads/";
        all.add(new Action("GET billing-settings", manage, id -> get("/api/v1/billing-settings")));
        all.add(new Action("PUT billing-settings", manage, id -> json(put("/api/v1/billing-settings"),
                "{\"autoBilling\":false,\"firstBillingMonth\":null,\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")));
        all.add(new Action("GET charge-heads", manage, id -> get("/api/v1/charge-heads")));
        all.add(new Action("POST charge-heads", manage, id -> json(post("/api/v1/charge-heads"), "{\"name\":\"Matrix\",\"description\":null,\"method\":\"FIXED_PER_FLAT\",\"appliesTo\":\"ALL_FLATS\","
                + "\"displayOrder\":1,\"rate\":" + RATE + "}")));
        all.add(new Action("GET charge-heads/{id}", manage, id -> get(h + id)));
        all.add(new Action("PUT charge-heads/{id}", manage, id -> json(put(h + id), "{\"name\":\"Matrix\",\"description\":null,\"method\":\"FIXED_PER_FLAT\","
                + "\"appliesTo\":\"ALL_FLATS\",\"displayOrder\":1,\"rate\":null,\"version\":0}")));
        all.add(new Action("POST activate", manage, id -> json(post(h + id + "/activate"), "{\"version\":0}")));
        all.add(new Action("POST deactivate", manage, id -> json(post(h + id + "/deactivate"), "{\"version\":0}")));
        all.add(new Action("DELETE charge-heads/{id}", manage, id -> delete(h + id + "?version=0")));
        all.add(new Action("POST rates", manage, id -> json(post(h + id + "/rates"), "{\"effectiveFrom\":\"" + MONTH + "\",\"residentialRate\":\"1.00\",\"version\":0}")));
        all.add(new Action("DELETE rates", manage, id -> delete(h + id + "/rates/" + UUID.randomUUID() + "?version=0")));
        all.add(new Action("GET head flats", manage, id -> get(h + id + "/flats")));
        all.add(new Action("PUT head flats", manage, id -> json(put(h + id + "/flats"), "{\"version\":0,\"flats\":[]}")));
        all.add(new Action("GET bill-runs/preview", manage, id -> get("/api/v1/bill-runs/preview?month=" + MONTH)));
        all.add(new Action("POST bill-runs", manage, id -> json(post("/api/v1/bill-runs"), "{\"month\":\"" + MONTH + "\"}")));
        all.add(new Action("GET bill-runs", Permission.BILLS_VIEW, id -> get("/api/v1/bill-runs")));
        all.add(new Action("GET bill-runs/{id}", Permission.BILLS_VIEW, id -> get("/api/v1/bill-runs/" + id)));
        all.add(new Action("GET bills", Permission.BILLS_VIEW, id -> get("/api/v1/bills")));
        all.add(new Action("GET bills/{id}", Permission.BILLS_VIEW, id -> get("/api/v1/bills/" + id)));
        all.add(new Action("POST bills cancel", manage, id -> json(post("/api/v1/bills/" + id + "/cancel"), "{\"reason\":\"Matrix reason\",\"version\":0}")));
        all.add(new Action("POST bills cancel-month", manage, id -> json(post("/api/v1/bills/cancel-month"),
                "{\"month\":\"" + MONTH + "\",\"confirmMonth\":\"" + MONTH + "\",\"reason\":\"Matrix reason\"}")));
        // F-006: one-time charges
        String charge = ChargesApi.fixed("Matrix charge", "100.00", java.time.LocalDate.now().plusDays(1));
        all.add(new Action("GET one-time-charges/defaults", manage, id -> get("/api/v1/one-time-charges/defaults")));
        all.add(new Action("GET one-time-charges", Permission.BILLS_VIEW, id -> get("/api/v1/one-time-charges")));
        all.add(new Action("GET one-time-charges/{id}", Permission.BILLS_VIEW, id -> get("/api/v1/one-time-charges/" + id)));
        all.add(new Action("POST one-time-charges/preview", manage, id -> json(post("/api/v1/one-time-charges/preview"), charge)));
        all.add(new Action("POST one-time-charges", manage, id -> json(post("/api/v1/one-time-charges").header("Idempotency-Key", UUID.randomUUID().toString()), ChargesApi.issueBody(charge, "0".repeat(64)))));
        all.add(new Action("POST one-time-charges cancel", manage, id -> json(post("/api/v1/one-time-charges/" + id + "/cancel"), "{\"reason\":\"Matrix reason\",\"confirmLiveBills\":1}")));
        all.add(new Action("GET my-bills", Permission.MY_BILLS, id -> get("/api/v1/my-bills")));
        all.add(new Action("GET my-bills/{id}", Permission.MY_BILLS, id -> get("/api/v1/my-bills/" + id)));
        // F-005: every endpoint E1 to E18 (the reminder text is made in the browser, so it has no endpoint)
        Permission pay = Permission.PAYMENTS_MANAGE;
        Permission dues = Permission.DUES_VIEW;
        String form = "{\"flatId\":\"" + UUID.randomUUID() + "\",\"amount\":\"100.00\",\"mode\":\"UPI\",\"receivedOn\":\"" + java.time.LocalDate.now() + "\",\"reference\":\"MATRIX123456\",\"receivedFrom\":\"Matrix Payer\"}";
        all.add(new Action("GET flat-accounts/{id}", dues, id -> get("/api/v1/flat-accounts/" + id)));
        all.add(new Action("POST payments/preview", pay, id -> json(post("/api/v1/payments/preview"), "{\"flatId\":\"" + id + "\",\"amount\":\"100.00\"}")));
        all.add(new Action("POST payments", pay, id -> json(post("/api/v1/payments").header("Idempotency-Key", UUID.randomUUID().toString()), form)));
        all.add(new Action("GET payments", dues, id -> get("/api/v1/payments")));
        all.add(new Action("GET payments/export", dues, id -> get("/api/v1/payments/export?format=xlsx&receivedFrom=2026-12-01&receivedTo=2026-12-31"))); // F-012 E9
        all.add(new Action("GET payments/{id}", dues, id -> get("/api/v1/payments/" + id)));
        all.add(new Action("POST payments reverse", pay, id -> json(post("/api/v1/payments/" + id + "/reverse"), "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Matrix reason\",\"version\":0}")));
        all.add(new Action("GET dues", dues, id -> get("/api/v1/dues")));
        all.add(new Action("GET dues/export", dues, id -> get("/api/v1/dues/export?format=xlsx"))); // F-012 E8
        all.add(new Action("GET opening-balances", dues, id -> get("/api/v1/opening-balances")));
        all.add(new Action("PUT opening-balances", pay, id -> json(put("/api/v1/opening-balances"), "{\"asOn\":\"" + java.time.LocalDate.now().minusDays(1) + "\",\"setupVersion\":null,\"rows\":[]}")));
        all.add(new Action("POST bills waive-late-fee", manage, id -> json(post("/api/v1/bills/" + id + "/waive-late-fee"), "{\"reason\":\"Matrix reason\",\"version\":0}")));
        all.add(new Action("GET payments receipt", dues, id -> get("/api/v1/payments/" + id + "/receipt")));
        all.add(new Action("GET bills pdf", Permission.BILLS_VIEW, id -> get("/api/v1/bills/" + id + "/pdf")));
        all.add(new Action("GET my-bills pdf", Permission.MY_BILLS, id -> get("/api/v1/my-bills/" + id + "/pdf")));
        all.add(new Action("GET my-dues", Permission.MY_DUES, id -> get("/api/v1/my-dues")));
        all.add(new Action("GET my-payments", Permission.MY_DUES, id -> get("/api/v1/my-payments")));
        all.add(new Action("GET my-payments/{id}", Permission.MY_DUES, id -> get("/api/v1/my-payments/" + id)));
        all.add(new Action("GET my-payments receipt", Permission.MY_DUES, id -> get("/api/v1/my-payments/" + id + "/receipt")));
        return all;
    }
}
