package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** F-009 design 7.1, 7.2: every address of complaints for all six roles, each with a current flat. Without a flat: {@code ComplaintVisibilityIT}. */
class ComplaintPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    /** Residents have complaints only with a current flat link. */
    @Override
    protected void prepare(LoggedIn in) {
        ResidentApiSupport.newLink(in, ResidentApiSupport.newFlat(in), "OWNER", null);
    }

    @Override
    protected List<Action> actions() {
        String mine = ComplaintApiSupport.MINE;
        String all = ComplaintApiSupport.ALL;
        return List.of(
                new Action("my complaints", Permission.COMPLAINTS_OWN, id -> get(mine)),
                new Action("raise", Permission.COMPLAINTS_OWN, id -> json(post(mine).header("Idempotency-Key", id.toString()),
                        "{\"category\":\"LIFT\",\"about\":\"COMMON_AREA\",\"title\":\"Lift stops\",\"description\":\"It stops between two floors.\"}")),
                new Action("open mine", Permission.COMPLAINTS_OWN, id -> get(mine + "/" + id)),
                new Action("all complaints", Permission.COMPLAINTS_MANAGE, id -> get(all)),
                new Action("open one", Permission.COMPLAINTS_MANAGE, id -> get(all + "/" + id)),
                new Action("who can be assigned", Permission.COMPLAINTS_MANAGE, id -> get(all + "/handlers")));
    }

    /** No address of complaints without a line above. */
    @Test
    void everyEndpointIsInTheMatrix() {
        assertThat(mappings.getHandlerMethods().keySet().stream().filter(i -> i.getPatternValues().stream().anyMatch(p -> p.contains("complaint")))).hasSize(actions().size());
    }
}
