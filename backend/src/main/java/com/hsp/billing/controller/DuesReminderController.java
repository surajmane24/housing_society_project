package com.hsp.billing.controller;

import com.hsp.billing.dto.BulkReminderFilter;
import com.hsp.billing.dto.BulkReminderPreview;
import com.hsp.billing.dto.BulkReminderResult;
import com.hsp.billing.dto.FlatReminderPreview;
import com.hsp.billing.dto.ReminderSent;
import com.hsp.billing.dto.SendReminderRequest;
import com.hsp.billing.service.DuesReminderService;
import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** F-010 E1 to E4 (US-14, US-15): dues reminders sent through HSP by a Society Admin or Treasurer ({@code DUES_REMIND}). */
@RestController
public class DuesReminderController {

    private final DuesReminderService service;

    public DuesReminderController(DuesReminderService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/flat-accounts/{flatId}/reminder")
    @PreAuthorize("hasAuthority('DUES_REMIND')")
    public FlatReminderPreview preview(@PathVariable UUID flatId) {
        return service.preview(flatId);
    }

    @PostMapping("/api/v1/flat-accounts/{flatId}/reminder")
    @PreAuthorize("hasAuthority('DUES_REMIND')")
    public ReminderSent send(@PathVariable UUID flatId, @Valid @RequestBody SendReminderRequest request) {
        return service.sendOne(CurrentUser.require(), flatId, request.requestKey());
    }

    @PostMapping("/api/v1/dues/reminders/preview")
    @PreAuthorize("hasAuthority('DUES_REMIND')")
    @RequestLimit(LimitedRequest.REMINDER_PREVIEW)
    public BulkReminderPreview previewMany(@Valid @RequestBody BulkReminderFilter request) {
        return service.previewMany(request);
    }

    @PostMapping("/api/v1/dues/reminders")
    @PreAuthorize("hasAuthority('DUES_REMIND')")
    @RequestLimit(LimitedRequest.REMINDER_SEND)
    public BulkReminderResult sendMany(@Valid @RequestBody BulkReminderFilter request) {
        return service.sendMany(CurrentUser.require(), request);
    }
}
