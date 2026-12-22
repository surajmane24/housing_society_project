package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.TestNotificationResult;
import com.hsp.notification.service.TestNotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** N10 (US-12): "Send me a test message" to the logged-in person only; at most 3 an hour (429 with the time to wait). */
@RestController
@RequestMapping("/api/v1/me/test-notification")
public class MyTestNotificationController {

    private final TestNotificationService tests;

    public MyTestNotificationController(TestNotificationService tests) {
        this.tests = tests;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public TestNotificationResult send() {
        return tests.send(CurrentUser.require());
    }
}
