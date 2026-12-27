package com.hsp.flat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tester, F-003 slice B, AC-13.2 / AC-13.8: the new endpoints of slice B (households, my flat, family, link proposals, F-002 changes)
 * for every role, from the table of design 7.1. The developer's {@code FlatPermissionMatrixIT} has only the slice A rows; the slice B
 * endpoints were checked in single tests ("not as rows of the matrix class", dev notes 10.9). Bodies are valid (the body is checked
 * before the permission rule runs).
 */
class HouseholdPermissionMatrixIT extends AbstractPermissionMatrixIT {

    private static final String PERSON = "{\"name\":\"Matrix Person\",\"email\":\"t9876500001@example.in\",\"mobile\":\"+919876500001\"}";

    @Override
    protected List<Action> actions() {
        List<Action> all = new ArrayList<>();
        String f = "/api/v1/flats/";
        Permission manage = Permission.RESIDENTS_MANAGE;
        all.add(new Action("POST owners", manage, id -> json(post(f + id + "/owners"), "{\"person\":" + PERSON + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":0}")));
        all.add(new Action("POST transfer", manage, id -> json(post(f + id + "/transfer"),
                "{\"date\":\"2024-01-01\",\"newOwners\":[" + PERSON + "],\"primaryIndex\":0,\"flatVersion\":0}")));
        all.add(new Action("POST tenancy", manage, id -> json(post(f + id + "/tenancy"), "{\"tenants\":[" + PERSON + "],\"primaryIndex\":0,\"movedInOn\":\"2024-01-01\",\"flatVersion\":0}")));
        all.add(new Action("PUT tenancy", manage, id -> json(put(f + id + "/tenancy/" + UUID.randomUUID()), "{\"policeVerification\":\"NOT_RECORDED\",\"version\":0}")));
        all.add(new Action("POST co-tenant", manage, id -> json(post(f + id + "/tenancy/" + UUID.randomUUID() + "/tenants"),
                "{\"person\":" + PERSON + ",\"movedInOn\":\"2024-01-01\",\"version\":0}")));
        all.add(new Action("POST move-out", manage, id -> json(post(f + id + "/tenancy/" + UUID.randomUUID() + "/move-out"), "{\"date\":\"2024-06-01\",\"version\":0}")));
        all.add(new Action("POST family (admin)", manage, id -> json(post(f + id + "/family"),
                "{\"household\":\"OWNER\",\"person\":" + PERSON + ",\"familyRelation\":\"SPOUSE\"}")));
        all.add(new Action("POST link end", manage, id -> json(post(f + id + "/links/" + UUID.randomUUID() + "/end"), "{\"date\":\"2024-06-01\",\"version\":0}")));
        all.add(new Action("POST link primary", manage, id -> json(post(f + id + "/links/" + UUID.randomUUID() + "/primary"), "{\"version\":0}")));
        all.add(new Action("PUT link dates", manage, id -> json(put(f + id + "/links/" + UUID.randomUUID() + "/dates"), "{\"movedInOn\":\"2020-01-01\",\"version\":0}")));
        all.add(new Action("DELETE link", manage, id -> delete(f + id + "/links/" + UUID.randomUUID() + "?version=0")));
        all.add(new Action("POST end-preview", manage, id -> json(post(f + id + "/end-preview"), "{\"scope\":\"OWNER_HOUSEHOLD\"}")));
        all.add(new Action("GET history", Permission.FLATS_VIEW, id -> get(f + id + "/history")));
        // US-10
        all.add(new Action("GET flat-link-proposals", manage, id -> get("/api/v1/flat-link-proposals")));
        all.add(new Action("POST flat-link-proposals/confirm", manage, id -> json(post("/api/v1/flat-link-proposals/confirm"),
                "{\"items\":[{\"memberId\":\"" + id + "\",\"memberVersion\":0,\"flatId\":\"" + id + "\",\"relation\":\"OWNER\",\"household\":\"OWNER\"}]}")));
        // my flat (US-9, US-7)
        all.add(new Action("GET my-flats", Permission.MY_FLAT, id -> get("/api/v1/my-flats")));
        all.add(new Action("GET my-flats/{id}", Permission.MY_FLAT, id -> get("/api/v1/my-flats/" + id)));
        all.add(new Action("POST my-flats family", Permission.HOUSEHOLD_FAMILY, id -> json(post("/api/v1/my-flats/" + id + "/family"),
                "{\"name\":\"Matrix Person\",\"email\":\"t9876500002@example.in\",\"mobile\":\"+919876500002\",\"familyRelation\":\"SPOUSE\"}")));
        all.add(new Action("POST my-flats family end", Permission.HOUSEHOLD_FAMILY, id -> json(post("/api/v1/my-flats/" + id + "/family/" + UUID.randomUUID() + "/end"),
                "{\"date\":\"2024-06-01\",\"version\":0}")));
        return all;
    }
}
