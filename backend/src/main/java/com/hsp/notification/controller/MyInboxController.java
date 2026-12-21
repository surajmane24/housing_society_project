package com.hsp.notification.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.InboxCount;
import com.hsp.notification.dto.InboxItemDetails;
import com.hsp.notification.dto.InboxItemPage;
import com.hsp.notification.service.InboxService;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** N1 to N5 (US-4): the caller's own inbox. The member always comes from the login, never from the request. */
@RestController
@RequestMapping("/api/v1/me/inbox-items")
public class MyInboxController {

    private final InboxService inbox;

    public MyInboxController(InboxService inbox) {
        this.inbox = inbox;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    @PagingParameters
    public InboxItemPage list(@RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(required = false) String category,
            @Parameter(hidden = true) PageQuery page) {
        return inbox.list(CurrentUser.require(), unreadOnly, category, page);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public InboxCount unreadCount() {
        return inbox.unreadCount(CurrentUser.require());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public InboxItemDetails get(@PathVariable UUID id) {
        return inbox.get(CurrentUser.require(), id);
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public InboxItemDetails read(@PathVariable UUID id) {
        return inbox.markRead(CurrentUser.require(), id);
    }

    @PostMapping("/read-all")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public InboxCount readAll() {
        return inbox.markAllRead(CurrentUser.require());
    }
}
