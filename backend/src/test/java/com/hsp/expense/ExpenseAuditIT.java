package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** F-007 AC-9.5, BR-13: one row per action with exactly the allowed content. */
class ExpenseAuditIT extends ExpenseApiSupport {

    private static final String[] SECRETS = {"Quentin", "Zorander", "descriptionQQ", "BILLNRX", "REFERX", "Ramesh", ".pdf"};

    private static Map<String, Object> detail(Map<String, Object> auditRow) {
        return JsonPath.read((String) auditRow.get("detail"), "$");
    }

    @Test
    void enteredChangedCancelled() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = read(upload(a, "Ramesh salary.pdf", "application/pdf", TestPhotos.pdf("x")).andExpect(status().isCreated()), "$.id");
        Object[] secret = {"vendor", "Quentin Zorander", "description", "descriptionQQ", "billNumber", "BILLNRX1", "paymentReference", "REFERX1", "amount", "7654321.09", "category", "WATER"};
        String id = expense(a, java.util.stream.Stream.concat(java.util.Arrays.stream(secret), java.util.stream.Stream.of("fileIds", List.of(file))).toArray());
        change(b, id, 0, "vendor", "Zorander Quentin", "description", null, "billNumber", "BILLNRX2", "paymentReference", "REFERX2", "paymentMode", null, "amount", "1.5", "category", "LIFT",
                "expenseDate", today().minusDays(1).toString(), "fileIds", List.of(pdf(b), pdf(b))).andExpect(status().isOk());
        approval(a, true);
        change(b, id, 1, "vendor", "Zorander Quentin", "description", null, "billNumber", "BILLNRX2", "paymentReference", "REFERX2", "paymentMode", null, "amount", "1.50", "category", "LIFT",
                "expenseDate", today().minusDays(1).toString(), "fileIds", List.of()).andExpect(status().isOk());
        cancel(a, id, 2, " entered by mistake ").andExpect(status().isOk());

        List<Map<String, Object>> rows = audit(a);
        assertThat(rows).extracting(r -> r.get("action")).containsExactly("EXPENSE_ENTERED", "EXPENSE_CHANGED", "EXPENSE_CHANGED", "EXPENSE_CANCELLED");
        assertThat(rows).allSatisfy(r -> assertThat(r).containsEntry("target_type", "EXPENSE").containsEntry("target_id", id));
        assertThat(rows).extracting(r -> r.get("actor")).doesNotContainNull();
        assertThat(rows.get(0).get("actor")).isNotEqualTo(rows.get(1).get("actor"));
        assertThat(detail(rows.get(0))).isEqualTo(Map.of("category", "WATER", "amount", "7654321.09", "expenseDate", today().toString(), "status", "RECORDED", "files", 1));
        assertThat(detail(rows.get(1))).isEqualTo(Map.of("fields", List.of("expenseDate", "category", "amount", "vendor", "description", "billNumber", "paymentMode", "paymentReference"),
                "from", Map.of("expenseDate", today().toString(), "category", "WATER", "amount", "7654321.09"),
                "to", Map.of("expenseDate", today().minusDays(1).toString(), "category", "LIFT", "amount", "1.50"), "filesAdded", 2, "filesRemoved", 1));
        assertThat(detail(rows.get(2))).as("the approval was switched on").isEqualTo(Map.of("fields", List.of("status"), "from", Map.of("status", "RECORDED"),
                "to", Map.of("status", "WAITING_APPROVAL"), "filesAdded", 0, "filesRemoved", 2));
        assertThat(detail(rows.get(3))).isEqualTo(Map.of("reason", "entered by mistake"));
        for (String s : SECRETS) {
            assertThat(rows.toString()).as(s).doesNotContain(s);
        }
    }

    /** BR-13: approved without a detail, rejected with the reason, the setting with both values; each by the person who did it. */
    @Test
    void approvedRejectedAndTheSetting() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        saveSetting(b, true, null).andExpect(status().isOk());
        String id = expense(a, "vendor", "Quentin Zorander", "description", "descriptionQQ", "billNumber", "BILLNRX1", "paymentReference", "REFERX1", "amount", "7654321.09");
        reject(b, id, 0, " no bill attached ").andExpect(status().isOk());
        change(a, id, 1, "vendor", "Quentin Zorander", "description", "descriptionQQ", "billNumber", "BILLNRX1", "paymentReference", "REFERX1", "amount", "7654321.09").andExpect(status().isOk());
        approve(b, id, 2).andExpect(status().isOk());
        List<Map<String, Object>> rows = audit(a);
        assertThat(rows).extracting(r -> r.get("action")).containsExactly("EXPENSE_SETTINGS_CHANGED", "EXPENSE_ENTERED", "EXPENSE_REJECTED", "EXPENSE_CHANGED", "EXPENSE_APPROVED");
        assertThat(detail(rows.get(2))).isEqualTo(Map.of("reason", "no bill attached"));
        assertThat(detail(rows.get(3))).isEqualTo(Map.of("fields", List.of("status"), "from", Map.of("status", "REJECTED"), "to", Map.of("status", "WAITING_APPROVAL"), "filesAdded", 0, "filesRemoved", 0));
        assertThat(rows.get(4).get("detail")).isNull();
        assertThat(rows.get(0).get("actor")).isEqualTo(rows.get(2).get("actor")).isEqualTo(rows.get(4).get("actor")).isNotEqualTo(rows.get(1).get("actor"));
        for (String s : SECRETS) {
            assertThat(rows.toString()).as(s).doesNotContain(s);
        }
    }

    /** What was refused leaves no row, and reading never writes one (design 7.3). */
    @Test
    void refusedOrReadLeavesNoRow() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        int all = count("audit_log", a);
        create(a, form("amount", "0")).andExpect(status().isBadRequest());
        change(b, id, 7).andExpect(status().isConflict());
        cancel(b, id, 0, "x").andExpect(status().isBadRequest());
        approve(b, id, 0).andExpect(status().isConflict());
        reject(b, id, 0, "no bill attached").andExpect(status().isConflict());
        saveSetting(a, true, null).andExpect(status().isForbidden());
        saveSetting(b, false, null).andExpect(status().isOk());
        download(b, id, file).andExpect(status().isOk());
        fetch(b, API + "/" + id).andExpect(status().isOk());
        fetch(b, API).andExpect(status().isOk());
        assertThat(count("audit_log", a)).isEqualTo(all);
        assertThat(audit(a)).hasSize(1);
    }
}
