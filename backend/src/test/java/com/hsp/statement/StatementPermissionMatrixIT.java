package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-012.1 AC-11.1: every address of this feature for all six roles and without a login. Each task that adds an address adds its line here. */
class StatementPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    @Override
    protected List<Action> actions() {
        String accounts = "/api/v1/bank-accounts";
        return List.of(
                new Action("list the bank accounts", Permission.PAYMENTS_MANAGE, id -> get(accounts)),
                new Action("add a bank account", Permission.PAYMENTS_MANAGE, id -> json(post(accounts), "{\"name\":\"Current\",\"last4\":\"4321\"}")),
                new Action("change a bank account", Permission.PAYMENTS_MANAGE, id -> json(put(accounts + "/" + id), "{\"name\":\"Current\",\"last4\":\"4321\",\"active\":true,\"version\":0}")),
                new Action("delete a bank account", Permission.PAYMENTS_MANAGE, id -> delete(accounts + "/" + id + "?version=0")));
    }

    /** No address of the module without a line above. */
    @Test
    void everyAddressOfTheModuleIsInTheMatrix() {
        assertThat(mappings.getHandlerMethods().values().stream().filter(m -> m.getBeanType().getPackageName().startsWith("com.hsp.statement"))).hasSize(actions().size());
    }
}
