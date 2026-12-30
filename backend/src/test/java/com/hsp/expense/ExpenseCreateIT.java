package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-007 US-1: enter an expense (E3). */
class ExpenseCreateIT extends ExpenseApiSupport {

    /** AC-1.2. */
    @Test
    void recordedWhenOff() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        var answer = create(a, form("vendor", "  Sharma Electricals ", "fileIds", List.of(file))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.counted").value(true)).andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.vendor").value("Sharma Electricals")).andExpect(jsonPath("$.amount").value("12500.00")).andExpect(jsonPath("$.category").value("REPAIRS_MAINTENANCE"))
                .andExpect(jsonPath("$.expenseDate").value(today().toString())).andExpect(jsonPath("$.billNumber").value("SE/2026/118")).andExpect(jsonPath("$.paymentMode").value("CHEQUE"))
                .andExpect(jsonPath("$.paymentReference").value("004512")).andExpect(jsonPath("$.enteredBy").value("Test Person")).andExpect(jsonPath("$.enteredAt").isNotEmpty())
                .andExpect(jsonPath("$.sentBy").doesNotExist()).andExpect(jsonPath("$.senderName").doesNotExist())
                .andExpect(jsonPath("$.allowed.change").value(true)).andExpect(jsonPath("$.allowed.cancel").value(true))
                .andExpect(jsonPath("$.files.length()").value(1)).andExpect(jsonPath("$.files[0].id").value(file)).andExpect(jsonPath("$.files[0].position").value(1));
        String id = read(answer, "$.id");
        assertThat(row(id)).containsEntry("status", "RECORDED").containsEntry("amount", new BigDecimal("12500.00")).containsEntry("entered_by_member_id", a.member().getId())
                .containsEntry("sender_member_id", null).containsEntry("submission_no", 0);
        assertThat(fileStatus(file)).isEqualTo("ATTACHED");
        assertThat(audit(a)).hasSize(1).first().satisfies(r -> assertThat(r).containsEntry("action", "EXPENSE_ENTERED").containsEntry("target_id", id));
    }

    /** AC-1.3. */
    @Test
    void waitingWhenOn() throws Exception {
        LoggedIn a = treasurer();
        approval(a, true);
        String id = read(create(a, form()).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.counted").value(false))
                .andExpect(jsonPath("$.sentBy").value("Test Person")).andExpect(jsonPath("$.senderName").value("Test Person")).andExpect(jsonPath("$.allowed.change").value(true)), "$.id");
        assertThat(row(id)).containsEntry("sender_member_id", a.member().getId()).containsEntry("submission_no", 1);
    }

    /** Only what is required; empty texts are stored as nothing. */
    @Test
    void theOptionalFieldsMayBeAbsentOrEmpty() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a, "description", null, "billNumber", "  ", "paymentMode", null, "paymentReference", "", "fileIds", null);
        assertThat(row(id)).containsEntry("description", null).containsEntry("bill_number", null).containsEntry("payment_mode", null).containsEntry("payment_reference", null);
    }

    /** AC-1.4: all errors at once, at their fields, in the language of the person; nothing is saved. */
    @Test
    void everyFieldErrorAtOnce() throws Exception {
        LoggedIn a = treasurer();
        invalid(create(a, Map.of()), "expenseDate", "category", "vendor", "amount");
        invalid(create(a, form("expenseDate", today().plusDays(1).toString(), "category", "FOOD", "vendor", "x", "amount", "0", "description", "d".repeat(201), "billNumber", "b".repeat(31),
                "paymentMode", "CARD", "paymentReference", "tab\there")), "expenseDate", "category", "vendor", "amount", "description", "billNumber", "paymentMode", "paymentReference");
        create(a, form("amount", "0")).andExpect(jsonPath("$.fieldErrors[0].message").value("Enter an amount from 0.01 to 99999999.99 with at most 2 decimals"));
        assertThat(count("expense", a)).isZero();
        assertThat(audit(a)).isEmpty();
    }

    /** AC-1.5. */
    @Test
    void exponentRefused() throws Exception {
        LoggedIn a = treasurer();
        for (String bad : new String[] {"1e3", "1E3", "0", "-5", "1.234", "100000000", "abc"}) {
            invalid(create(a, form("amount", bad)), "amount");
        }
        send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(body(form()).replace("\"12500.00\"", "1e3")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
        assertThat(count("expense", a)).isZero();
        for (String good : new String[] {"0.01", "99999999.99"}) {
            assertThat(row(expense(a, "amount", good))).containsEntry("amount", new BigDecimal(good));
        }
    }

    /** AC-1.7: the second press of "Save", or the same request after a lost answer. */
    @Test
    void sameKeySameFormIsOneExpense() throws Exception {
        LoggedIn a = treasurer();
        approval(a, true);
        String key = UUID.randomUUID().toString();
        Map<String, Object> form = form("fileIds", List.of(pdf(a)));
        String first = create(a, key, form).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        create(a, key, form).andExpect(status().isOk()).andExpect(content().json(first));
        assertThat(count("expense", a)).isEqualTo(1);
        assertThat(audit(a)).hasSize(1);
        assertThat(db.queryForObject("select submission_no from expense where society_id = ?", Integer.class, a.society().getId())).isEqualTo(1);
    }

    /** AC-1.7: also when the expense was changed or cancelled in the meantime, the old form does not come back to life. */
    @Test
    void sameKeyAfterACancelShowsTheCancelledExpense() throws Exception {
        LoggedIn a = treasurer();
        String key = UUID.randomUUID().toString();
        Map<String, Object> form = form();
        String id = read(create(a, key, form), "$.id");
        cancel(a, id, 0, "typed twice").andExpect(status().isOk());
        create(a, key, form).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(count("expense", a)).isEqualTo(1);
    }

    @Test
    void sameKeyOtherContentOrOtherPersonIsRefused() throws Exception {
        LoggedIn a = treasurer();
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form()), "$.id");
        refused(create(a, key, form("amount", "12500.01")), 409, "EXPENSE_ALREADY_SAVED").andExpect(jsonPath("$.expenseId").value(id));
        refused(create(a, key, form("fileIds", List.of(pdf(a)))), 409, "EXPENSE_ALREADY_SAVED");
        refused(create(colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN), key, form()), 409, "EXPENSE_ALREADY_SAVED");
        assertThat(count("expense", a)).isEqualTo(1);
        assertThat(row(id)).containsEntry("amount", new BigDecimal("12500.00"));
        // the key belongs to the society: the same key somewhere else is a new expense
        create(treasurer(), key, form()).andExpect(status().isCreated());
    }

    @Test
    void theKeyIsRequired() throws Exception {
        LoggedIn a = treasurer();
        invalid(create(a, "not-a-key", form()), "idempotencyKey");
        invalid(send(a, post(API).contentType(MediaType.APPLICATION_JSON).content(body(form()))), "idempotencyKey");
    }

    /** AC-1.8: one wrong file and nothing at all is saved; the good file can be used by the next try. */
    @Test
    void nothingSavedOnError() throws Exception {
        LoggedIn a = treasurer();
        String good = pdf(a);
        String key = UUID.randomUUID().toString();
        refused(create(a, key, form("fileIds", List.of(good, UUID.randomUUID().toString()))), 404, "FILE_NOT_FOUND");
        invalid(create(a, key, form("fileIds", List.of(good), "amount", "0")), "amount");
        invalid(create(a, key, form("fileIds", List.of(good, good))), "fileIds");
        assertThat(count("expense", a)).isZero();
        assertThat(audit(a)).isEmpty();
        assertThat(fileStatus(good)).isEqualTo("PENDING");
        create(a, key, form("fileIds", List.of(good))).andExpect(status().isCreated());
        assertThat(fileStatus(good)).isEqualTo("ATTACHED");
    }

    /** AC-1.9: stored and given back exactly as typed. */
    @Test
    void hostileTextIsOnlyText() throws Exception {
        LoggedIn a = treasurer();
        String script = "<script>alert(1)</script>";
        create(a, form("vendor", "A" + script, "description", script, "billNumber", "=1+1")).andExpect(status().isCreated()).andExpect(jsonPath("$.vendor").value("A" + script))
                .andExpect(jsonPath("$.description").value(script)).andExpect(jsonPath("$.billNumber").value("=1+1"));
        for (String vendor : new String[] {"=1+1", script, "\u202Egnp.llib", "a\u0000b"}) {
            invalid(create(a, form("vendor", vendor)), "vendor");
        }
    }

    /** AC-B059.1, .2: the texts say what to change, in the language of the caller (hi and mr are drafts, D-14); an exponent is no comma. */
    @Test
    void theFirstSignAndTheCommasAreNamed() throws Exception {
        LoggedIn a = treasurer();
        Map<String, List<String>> texts = Map.of("en", List.of("Paid to must start with a letter or a digit.", "Type the amount without commas, for example 12500.00."),
                "hi", List.of("\"किसे भुगतान किया\" किसी अक्षर या अंक से शुरू होना चाहिए।", "राशि बिना अल्पविराम के लिखें, जैसे 12500.00।"),
                "mr", List.of("\"कोणाला दिले\" अक्षराने किंवा अंकाने सुरू झाले पाहिजे.", "रक्कम स्वल्पविरामाशिवाय लिहा, उदा. 12500.00."));
        for (var language : texts.entrySet()) {
            for (String vendor : List.of("<b>x</b>", "=1+1")) {
                inLanguage(a, language.getKey(), form("vendor", vendor)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("vendor")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.vendorStart"))
                        .andExpect(jsonPath("$.fieldErrors[0].message").value(language.getValue().get(0)));
            }
            for (String amount : List.of("12,500.00", "1,00,000")) {
                inLanguage(a, language.getKey(), form("amount", amount)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("amount")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.amountCommas"))
                        .andExpect(jsonPath("$.fieldErrors[0].message").value(language.getValue().get(1)));
            }
        }
        create(a, form("amount", "1e2")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("amount")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.money"));
        create(a, form("amount", "1,a")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("amount")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.money"));
        assertThat(count("expense", a)).isZero();
    }

    private org.springframework.test.web.servlet.ResultActions inLanguage(LoggedIn a, String language, Map<String, Object> form) throws Exception {
        return send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).header("Accept-Language", language).contentType(MediaType.APPLICATION_JSON).content(body(form)));
    }

    /** AC-9.7 (B-051): the number of files is looked at first, and a large body is not even read. */
    @Test
    void manyFileIdsFast() throws Exception {
        LoggedIn a = treasurer();
        create(a, form()).andExpect(status().isCreated()); // everything is loaded
        List<String> six = java.util.stream.Stream.generate(() -> UUID.randomUUID().toString()).limit(6).toList();
        var answer = create(a, form("fileIds", six, "amount", "0"));
        invalid(answer, "fileIds");
        answer.andExpect(jsonPath("$.fieldErrors[0].message").value(containsString("5")));

        String form = body(form()).replace("[]", "%s");
        assertThat(form).contains("%s");
        String nulls = String.join(",", java.util.Collections.nCopies(3000, "null"));
        String manyNulls = String.join(",", java.util.Collections.nCopies(40_000, "null"));
        long start = System.nanoTime();
        invalid(send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(form.replace("%s", "[" + nulls + "]"))), "fileIds");
        refused(send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(form.replace("%s", "[" + manyNulls + "]"))), 413,
                "REQUEST_TOO_LARGE");
        refused(create(a, form("description", "d".repeat(17 * 1024))), 413, "REQUEST_TOO_LARGE");
        assertThat((System.nanoTime() - start) / 1_000_000).as("three refusals, ms").isLessThan(1000);
        invalid(create(a, form("fileIds", java.util.Arrays.asList(pdf(a), null))), "fileIds");
        assertThat(count("expense", a)).isEqualTo(1);
    }
}
