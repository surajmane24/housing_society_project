package com.hsp.flat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.ArrayList;
import java.util.List;

/**
 * AC-13.8: every new endpoint of F-003 for every role, from the table of design 7.1. Each task that adds an endpoint adds its
 * row here (the mechanism is in {@link AbstractPermissionMatrixIT}). Slice A: the society profile; wings and flats follow in T-14 and T-15.
 */
class FlatPermissionMatrixIT extends AbstractPermissionMatrixIT {

    static final String SOCIETY_BODY = "{\"name\":\"Matrix Society\",\"addressLine1\":\"1 Test Road\",\"city\":\"Pune\",\"stateCode\":\"MH\","
            + "\"pinCode\":\"411001\",\"areaBasis\":\"CARPET\",\"version\":0}";

    @Override
    protected List<Action> actions() {
        List<Action> all = new ArrayList<>();
        all.add(new Action("GET /society", Permission.SOCIETY_VIEW, id -> get("/api/v1/society")));
        all.add(new Action("PUT /society", Permission.SOCIETY_EDIT, id -> json(put("/api/v1/society"), SOCIETY_BODY)));
        return all;
    }
}
