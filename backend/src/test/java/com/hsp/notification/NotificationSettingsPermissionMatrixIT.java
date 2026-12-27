package com.hsp.notification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import java.util.ArrayList;
import java.util.List;

/** F-010 design 7.1 (AC-18.1, AC-11.3, AC-13.3, AC-9.5): slice D endpoints against every role (the inbox ones are in {@link NotificationPermissionMatrixIT}). */
class NotificationSettingsPermissionMatrixIT extends AbstractPermissionMatrixIT {

    private static final String SETTINGS = "{\"autoDuesReminders\":false,\"dueSoonDays\":3,\"overdueRepeatDays\":7,\"tenantsIncluded\":true,"
            + "\"residentBillPayment\":true,\"version\":0}";

    private static final String MY_SWITCH = "{\"preferences\":[{\"category\":\"TEST_NOTICES\",\"channel\":\"PUSH\",\"enabled\":true}]}";

    @Override
    protected List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        actions.add(new Action("GET /notification-settings", Permission.NOTIFICATION_SETTINGS_MANAGE, id -> get("/api/v1/notification-settings")));
        actions.add(new Action("PUT /notification-settings", Permission.NOTIFICATION_SETTINGS_MANAGE,
                id -> json(put("/api/v1/notification-settings"), SETTINGS)));
        actions.add(new Action("GET /me/notification-settings", Permission.NOTIFICATIONS_OWN, id -> get("/api/v1/me/notification-settings")));
        actions.add(new Action("PUT /me/notification-settings", Permission.NOTIFICATIONS_OWN, id -> json(put("/api/v1/me/notification-settings"), MY_SWITCH)));
        actions.add(new Action("POST /me/test-notification", Permission.NOTIFICATIONS_OWN, id -> post("/api/v1/me/test-notification")));
        actions.add(new Action("GET /me/test-notification/{id}", Permission.NOTIFICATIONS_OWN, id -> get("/api/v1/me/test-notification/" + id)));
        actions.add(new Action("GET /notifications", Permission.NOTIFICATION_LOG_VIEW, id -> get("/api/v1/notifications")));
        actions.add(new Action("GET /notifications/{id}", Permission.NOTIFICATION_LOG_VIEW, id -> get("/api/v1/notifications/" + id)));
        return actions;
    }
}
