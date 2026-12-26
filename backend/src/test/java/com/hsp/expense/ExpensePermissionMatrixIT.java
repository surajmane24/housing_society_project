package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.time.BusinessTime;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-007 AC-9.4: every action of requirements 4a for all six roles (E1 to E13). */
class ExpensePermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired Clock clock;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    private String form(String more) {
        return "{\"expenseDate\":\"" + BusinessTime.today(clock) + "\",\"category\":\"WATER\",\"vendor\":\"Tanker\",\"amount\":\"1.00\"" + more + "}";
    }

    @Override
    protected List<Action> actions() {
        String api = "/api/v1/expenses";
        return List.of(
                new Action("list", Permission.EXPENSES_VIEW, id -> get(api)),
                new Action("list as a file", Permission.EXPENSES_VIEW, id -> get(api + "/export?month=2026-12&format=xlsx")), // F-012 E10
                new Action("details", Permission.EXPENSES_VIEW, id -> get(api + "/" + id)),
                new Action("see the setting", Permission.EXPENSES_VIEW, id -> get("/api/v1/expense-settings")),
                new Action("change the setting", Permission.EXPENSE_SETTINGS_MANAGE, id -> json(put("/api/v1/expense-settings"), "{\"approvalRequired\":false}")),
                new Action("summary", Permission.EXPENSES_VIEW, id -> get("/api/v1/expense-summary")),
                new Action("open a file", Permission.EXPENSES_VIEW, id -> get(api + "/" + id + "/files/" + UUID.randomUUID())),
                new Action("enter", Permission.EXPENSES_MANAGE, id -> json(post(api).header("Idempotency-Key", id.toString()), form(""))),
                new Action("change", Permission.EXPENSES_MANAGE, id -> json(put(api + "/" + id), form(",\"version\":0"))),
                new Action("cancel", Permission.EXPENSES_MANAGE, id -> json(post(api + "/" + id + "/cancel"), "{\"version\":0,\"reason\":\"typed twice\"}")),
                new Action("approve", Permission.EXPENSES_APPROVE, id -> json(post(api + "/" + id + "/approve"), "{\"version\":0}")),
                new Action("reject", Permission.EXPENSES_APPROVE, id -> json(post(api + "/" + id + "/reject"), "{\"version\":0,\"reason\":\"no bill attached\"}")),
                new Action("upload a file", Permission.EXPENSES_MANAGE, id -> multipart("/api/v1/expense-files").file(new MockMultipartFile("file", "b.pdf", "application/pdf",
                        TestPhotos.pdf(id.toString())))),
                new Action("take back a file", Permission.EXPENSES_MANAGE, id -> delete("/api/v1/expense-files/" + id)));
    }

    /** A refused role leaves nothing behind. */
    @Test
    void nothingIsWrittenByARefusedRole() throws Exception {
        var in = login.active(java.util.Set.of(com.hsp.common.security.Role.COMMITTEE_MEMBER, com.hsp.common.security.Role.OWNER));
        for (Action a : actions()) {
            mvc.perform(a.request().apply(UUID.randomUUID()).header("Authorization", in.bearer()));
        }
        for (String table : new String[] {"expense", "expense_settings", "stored_file"}) {
            assertThat(OwnerJdbc.template().queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, in.society().getId())).as(table).isZero();
        }
    }

    /** No endpoint of expenses without a line above, and none that deletes an expense (BR-5). */
    @Test
    void everyExpenseEndpointIsInTheMatrix() {
        var found = mappings.getHandlerMethods().keySet().stream().filter(i -> i.getPatternValues().stream().anyMatch(p -> p.startsWith("/api/v1/expense"))).toList();
        assertThat(found).hasSize(actions().size());
        assertThat(found).noneMatch(i -> i.getMethodsCondition().getMethods().contains(RequestMethod.DELETE) && i.getPatternValues().stream().anyMatch(p -> p.startsWith("/api/v1/expenses")));
    }
}
