package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.TestNotificationResult;
import com.hsp.notification.service.TestNotificationService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * N10 (US-12, B-046): "Send me a test message" to the logged-in person only; at most 3 an hour (429 with the time to wait). The message is sent
 * after the answer; the result per Channel is read by its id, for one hour and only by the person who asked.
 */
@RestController
@RequestMapping("/api/v1/me/test-notification")
public class MyTestNotificationController {

    private final TestNotificationService tests;

    public MyTestNotificationController(TestNotificationService tests) {
        this.tests = tests;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public TestNotificationResult send() {
        return tests.send(CurrentUser.require());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public TestNotificationResult result(@PathVariable UUID id) {
        return tests.result(CurrentUser.require(), id);
    }
}
