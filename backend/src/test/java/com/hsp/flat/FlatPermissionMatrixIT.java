package com.hsp.flat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.mock.web.MockMultipartFile;

/**
 * AC-13.8: every new endpoint of F-003 for every role, from the table of design 7.1. Each task that adds an endpoint adds its
 * row here (the mechanism is in {@link AbstractPermissionMatrixIT}). Slice A: the society profile (T-13), wings (T-14), flats (T-15); households follow in slice B, import and export in slice C.
 */
class FlatPermissionMatrixIT extends AbstractPermissionMatrixIT {

    static final String SOCIETY_BODY = "{\"name\":\"Matrix Society\",\"addressLine1\":\"1 Test Road\",\"city\":\"Pune\",\"stateCode\":\"MH\","
            + "\"pinCode\":\"411001\",\"areaBasis\":\"CARPET\",\"version\":0}";

    @Override
    protected List<Action> actions() {
        List<Action> all = new ArrayList<>();
        all.add(new Action("GET /society", Permission.SOCIETY_VIEW, id -> get("/api/v1/society")));
        all.add(new Action("PUT /society", Permission.SOCIETY_EDIT, id -> json(put("/api/v1/society"), SOCIETY_BODY)));
        // wings (T-14)
        all.add(new Action("GET /wings", Permission.FLATS_VIEW, id -> get("/api/v1/wings")));
        all.add(new Action("GET /wings/{id}", Permission.FLATS_VIEW, id -> get("/api/v1/wings/" + id)));
        all.add(new Action("POST /wings", Permission.FLATS_EDIT, id -> json(post("/api/v1/wings"), "{\"code\":\"M" + (System.nanoTime() % 100000) + "\"}")));
        all.add(new Action("PUT /wings/{id}", Permission.FLATS_EDIT, id -> json(put("/api/v1/wings/" + id), "{\"code\":\"M1\",\"version\":0}")));
        all.add(new Action("DELETE /wings/{id}", Permission.FLATS_EDIT, id -> delete("/api/v1/wings/" + id + "?version=0")));
        // flats (T-15)
        String flat = "{\"wingId\":\"" + UUID.randomUUID() + "\",\"number\":\"1\",\"floor\":1,\"type\":\"TWO_BHK\",\"use\":\"RESIDENTIAL\",\"area\":\"650\",\"ownerLivesHere\":true,\"version\":0}";
        all.add(new Action("GET /flats", Permission.FLATS_VIEW, id -> get("/api/v1/flats")));
        all.add(new Action("GET /flats/{id}", Permission.FLATS_VIEW, id -> get("/api/v1/flats/" + id)));
        all.add(new Action("POST /flats", Permission.FLATS_EDIT, id -> json(post("/api/v1/flats"), flat)));
        all.add(new Action("PUT /flats/{id}", Permission.FLATS_EDIT, id -> json(put("/api/v1/flats/" + id), flat)));
        all.add(new Action("DELETE /flats/{id}", Permission.FLATS_EDIT, id -> delete("/api/v1/flats/" + id + "?version=0")));
        // import and export (T-30 to T-32, slice C): the file is valid multipart, because the request is read before the permission rule runs
        MockMultipartFile file = new MockMultipartFile("file", "f.xlsx", "application/octet-stream", new byte[] {1, 2, 3});
        all.add(new Action("GET /flats/export", Permission.FLATS_EXPORT, id -> get("/api/v1/flats/export")));
        all.add(new Action("GET /flat-imports/template", Permission.FLATS_IMPORT, id -> get("/api/v1/flat-imports/template")));
        all.add(new Action("POST /flat-imports/preview", Permission.FLATS_IMPORT, id -> multipart("/api/v1/flat-imports/preview").file(file)));
        all.add(new Action("POST /flat-imports/error-file", Permission.FLATS_IMPORT, id -> multipart("/api/v1/flat-imports/error-file").file(file)));
        all.add(new Action("POST /flat-imports", Permission.FLATS_IMPORT, id -> multipart("/api/v1/flat-imports").file(file).param("fileHash", "x")));
        return all;
    }
}
