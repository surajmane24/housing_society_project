package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-012.1 AC-11.1: every address of this feature for all six roles and without a login. Each task that adds an address adds its line here. */
class StatementPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    @Override
    protected List<Action> actions() {
        String accounts = "/api/v1/bank-accounts";
        String statements = "/api/v1/bank-statements";
        String lines = "/api/v1/bank-statement-lines";
        return List.of(
                new Action("list the bank accounts", Permission.PAYMENTS_MANAGE, id -> get(accounts)),
                new Action("add a bank account", Permission.PAYMENTS_MANAGE, id -> json(post(accounts), "{\"name\":\"Current\",\"last4\":\"4321\"}")),
                new Action("change a bank account", Permission.PAYMENTS_MANAGE, id -> json(put(accounts + "/" + id), "{\"name\":\"Current\",\"last4\":\"4321\",\"active\":true,\"version\":0}")),
                new Action("delete a bank account", Permission.PAYMENTS_MANAGE, id -> delete(accounts + "/" + id + "?version=0")),
                new Action("look at a statement file", Permission.PAYMENTS_MANAGE, id -> file(statements + "/preview", id)),
                new Action("read sample rows", Permission.PAYMENTS_MANAGE, id -> json(post(statements + "/preview-rows"), "{\"layout\":{\"headingRow\":1,\"amountForm\":\"TWO_COLUMNS\",\"columns\":{\"date\":0,\"text\":1,\"moneyIn\":2}},\"rows\":[{\"cells\":[\"a\"]}]}")),
                new Action("save a statement", Permission.PAYMENTS_MANAGE, id -> file(statements, id).param("fileHash", "x").param("layout", "{}").header("Idempotency-Key", id)),
                new Action("list the statements", Permission.PAYMENTS_MANAGE, id -> get(statements)),
                new Action("read a statement", Permission.PAYMENTS_MANAGE, id -> get(statements + "/" + id)),
                new Action("match a statement again", Permission.PAYMENTS_MANAGE, id -> post(statements + "/" + id + "/match")),
                new Action("read the lines", Permission.PAYMENTS_MANAGE, id -> get(statements + "/" + id + "/lines?tab=CHECK")),
                new Action("count the open lines", Permission.PAYMENTS_MANAGE, id -> get(statements + "/open-count")),
                new Action("where a payment came from", Permission.PAYMENTS_MANAGE, id -> get(lines + "/by-payment/" + id)),
                new Action("delete a statement", Permission.PAYMENTS_MANAGE, id -> delete(statements + "/" + id + "?version=0")),
                new Action("choose the flat of a line", Permission.PAYMENTS_MANAGE, id -> json(put(lines + "/" + id + "/flats"), "{\"version\":0,\"parts\":[{\"flatId\":\"" + id + "\",\"amount\":\"1.00\"}]}")),
                new Action("what would be recorded", Permission.PAYMENTS_MANAGE, id -> get(statements + "/" + id + "/record-summary")),
                new Action("start a run", Permission.PAYMENTS_MANAGE, id -> json(post(statements + "/" + id + "/record-runs").header("Idempotency-Key", UUID.randomUUID().toString()),
                        "{\"payments\":1,\"total\":\"1.00\",\"stamp\":\"" + "0".repeat(64) + "\"}")),
                new Action("the next lines of a run", Permission.PAYMENTS_MANAGE, id -> post("/api/v1/bank-statement-record-runs/" + id + "/next")),
                new Action("read a run", Permission.PAYMENTS_MANAGE, id -> get("/api/v1/bank-statement-record-runs/" + id)),
                new Action("list the remembered payers", Permission.PAYMENTS_MANAGE, id -> get("/api/v1/remembered-payers")),
                new Action("delete a remembered payer", Permission.PAYMENTS_MANAGE, id -> delete("/api/v1/remembered-payers/" + id + "?version=0")),
                new Action("forget the choice", Permission.PAYMENTS_MANAGE, id -> delete(lines + "/" + id + "/flats?version=0")),
                new Action("change a line", Permission.PAYMENTS_MANAGE, id -> json(patch(lines + "/" + id), "{\"version\":0,\"hold\":true}")),
                new Action("set a line aside", Permission.PAYMENTS_MANAGE, id -> json(post(lines + "/" + id + "/set-aside"), "{\"version\":0,\"reason\":\"INTEREST\"}")),
                new Action("bring a line back", Permission.PAYMENTS_MANAGE, id -> json(post(lines + "/" + id + "/bring-back"), "{\"version\":0}")));
    }

    private static MockMultipartHttpServletRequestBuilder file(String address, UUID account) {
        MockMultipartHttpServletRequestBuilder b = multipart(address).file(new MockMultipartFile("file", "a.csv", "text/csv", "a,b,c".getBytes(StandardCharsets.US_ASCII)));
        b.param("bankAccountId", account.toString());
        return b;
    }

    /** No address of the module without a line above. */
    @Test
    void everyAddressOfTheModuleIsInTheMatrix() {
        assertThat(mappings.getHandlerMethods().values().stream().filter(m -> m.getBeanType().getPackageName().startsWith("com.hsp.statement"))).hasSize(actions().size());
    }
}
