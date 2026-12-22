package com.hsp.notification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.List;

/** F-010 design 7.1 (AC-18.1): every role against the inbox endpoints N1 to N5 (later slices add their endpoints here). */
class NotificationPermissionMatrixIT extends AbstractPermissionMatrixIT {

    @Override
    protected List<Action> actions() {
        return List.of(
                new Action("GET /me/inbox-items", Permission.NOTIFICATIONS_OWN, id -> get("/api/v1/me/inbox-items")),
                new Action("GET /me/inbox-items/unread-count", Permission.NOTIFICATIONS_OWN, id -> get("/api/v1/me/inbox-items/unread-count")),
                new Action("GET /me/inbox-items/{id}", Permission.NOTIFICATIONS_OWN, id -> get("/api/v1/me/inbox-items/" + id)),
                new Action("POST /me/inbox-items/{id}/read", Permission.NOTIFICATIONS_OWN, id -> post("/api/v1/me/inbox-items/" + id + "/read")),
                new Action("POST /me/inbox-items/read-all", Permission.NOTIFICATIONS_OWN, id -> post("/api/v1/me/inbox-items/read-all")),
                // slice C: N12 (N11 needs a phone-app session: every role is checked in DeviceRegistrationIT)
                new Action("DELETE /me/devices/{installationId}", Permission.NOTIFICATIONS_OWN,
                        id -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/me/devices/" + id)));
    }
}
