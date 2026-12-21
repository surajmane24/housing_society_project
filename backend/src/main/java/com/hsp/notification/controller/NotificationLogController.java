package com.hsp.notification.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.text.SafeText;
import com.hsp.notification.dto.NotificationLogDetails;
import com.hsp.notification.dto.NotificationLogPage;
import com.hsp.notification.service.NotificationLogService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** N15, N16 (US-13): the notification log of my society for the committee (Society Admin all, Treasurer money and committee alerts). */
@RestController
@Validated
@RequestMapping("/api/v1/notifications")
public class NotificationLogController {

    private final NotificationLogService log;

    public NotificationLogController(NotificationLogService log) {
        this.log = log;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATION_LOG_VIEW')")
    @PagingParameters
    public NotificationLogPage list(@RequestParam(required = false) String type, @RequestParam(required = false) String category,
            @RequestParam(required = false) String status, @RequestParam(required = false) UUID flatId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @Size(max = 50, message = "{validation.size}") @SafeText String search,
            @Parameter(hidden = true) PageQuery page) {
        return log.list(CurrentUser.require(), new NotificationLogService.Filters(type, category, status, flatId, from, to, search), page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTIFICATION_LOG_VIEW')")
    public NotificationLogDetails get(@PathVariable UUID id) {
        return log.get(CurrentUser.require(), id);
    }
}
