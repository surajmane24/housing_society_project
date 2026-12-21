package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.device.DeviceRegistrationService;
import com.hsp.notification.dto.DeviceRegistrationRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** N11, N12 (US-7): the caller's own phones. The member and the session always come from the login, never from the request. */
@RestController
@RequestMapping("/api/v1/me/devices")
public class MyDeviceController {

    private final DeviceRegistrationService devices;

    public MyDeviceController(DeviceRegistrationService devices) {
        this.devices = devices;
    }

    /** N11: registers the phone app of this session for push (403 for a web session). */
    @PutMapping("/{installationId}")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public ResponseEntity<Void> register(@PathVariable UUID installationId, @Valid @RequestBody DeviceRegistrationRequest body) {
        devices.register(CurrentUser.require(), installationId, body.platform(), body.pushToken(), body.appLanguage());
        return ResponseEntity.noContent().build();
    }

    /** N12: removes the caller's registration of this installation (204 also when there is none). */
    @DeleteMapping("/{installationId}")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public ResponseEntity<Void> unregister(@PathVariable UUID installationId) {
        devices.unregister(CurrentUser.require(), installationId);
        return ResponseEntity.noContent().build();
    }
}
