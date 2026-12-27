package com.hsp.people;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import java.util.ArrayList;
import java.util.List;

/**
 * AC-3.1, BR-10: every cell of the permission table of F-002 design 4a for /people and /me. The mechanism (six roles,
 * unions, no login, invited admin) is in {@link AbstractPermissionMatrixIT}; F-003 has its own list in
 * {@code FlatPermissionMatrixIT}.
 */
class PermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Override
    protected List<Action> actions() {
        String version = "{\"version\":0}";
        List<Action> all = new ArrayList<>();
        all.add(new Action("GET /people", Permission.PEOPLE_VIEW, id -> get("/api/v1/people")));
        all.add(new Action("GET /people/{id}", Permission.PEOPLE_VIEW, id -> get("/api/v1/people/" + id)));
        all.add(new Action("GET /people/email-summary", Permission.PEOPLE_LOGIN_EMAIL, id -> get("/api/v1/people/email-summary")));
        all.add(new Action("POST /people", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people"),
                "{\"name\":\"Matrix Person\"," + TestPeople.emailField() + "\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")));
        all.add(new Action("PUT /people/{id}", Permission.PEOPLE_EDIT, id -> json(put("/api/v1/people/" + id),
                "{\"name\":\"Matrix Person\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":0}")));
        all.add(new Action("PUT /people/{id}/mobile", Permission.PEOPLE_EDIT, id -> json(put("/api/v1/people/" + id + "/mobile"),
                "{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":0}")));
        all.add(new Action("PUT /people/{id}/login-email", Permission.PEOPLE_LOGIN_EMAIL, id -> json(put("/api/v1/people/" + id + "/login-email"),
                "{" + TestPeople.emailField() + "\"version\":0,\"confirmed\":true}")));
        all.add(new Action("POST /people/{id}/deactivate", Permission.PEOPLE_DEACTIVATE, id -> json(post("/api/v1/people/" + id + "/deactivate"), version)));
        all.add(new Action("POST /people/{id}/reactivate", Permission.PEOPLE_DEACTIVATE, id -> json(post("/api/v1/people/" + id + "/reactivate"), version)));
        all.add(new Action("POST /people/{id}/invite/renew", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people/" + id + "/invite/renew"), version)));
        all.add(new Action("POST /people/{id}/invite/cancel", Permission.PEOPLE_INVITE, id -> json(post("/api/v1/people/" + id + "/invite/cancel"), version)));
        all.add(new Action("GET /me", Permission.PROFILE_OWN, id -> get("/api/v1/me")));
        all.add(new Action("PUT /me", Permission.PROFILE_OWN, id -> json(put("/api/v1/me"),
                "{\"name\":\"Matrix Person\",\"language\":\"en\",\"version\":0}")));
        String change = "/api/v1/me/login-email/change";
        all.add(new Action("GET /me/login-email/change", Permission.PROFILE_OWN, id -> get(change)));
        all.add(new Action("POST /me/login-email/change", Permission.PROFILE_OWN, id -> post(change)));
        all.add(new Action("POST /me/login-email/change/current-code", Permission.PROFILE_OWN, id -> json(post(change + "/current-code"), "{\"code\":\"123456\"}")));
        all.add(new Action("POST /me/login-email/change/new-address", Permission.PROFILE_OWN, id -> json(post(change + "/new-address"), "{\"email\":\"new@example.in\"}")));
        all.add(new Action("POST /me/login-email/change/new-code", Permission.PROFILE_OWN,
                id -> json(post(change + "/new-code"), "{\"email\":\"new@example.in\",\"code\":\"123456\"}")));
        all.add(new Action("DELETE /me/login-email/change", Permission.PROFILE_OWN, id -> delete(change)));
        all.add(new Action("POST /me/activation", Permission.PROFILE_OWN, id -> json(post("/api/v1/me/activation"),
                "{\"name\":\"Matrix Person\",\"language\":\"en\",\"version\":0}")));
        return all;
    }
}
