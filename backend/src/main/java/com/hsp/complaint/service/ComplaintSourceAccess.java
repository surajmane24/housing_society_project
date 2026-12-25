package com.hsp.complaint.service;

import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.notification.api.NotificationSourceAccess;
import com.hsp.notification.api.Source;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** "Open" of an Inbox item about a complaint (AC-14.10): only while the person may see the complaint, or the list of the handlers; the item itself stays (Q26). */
@Component
class ComplaintSourceAccess implements NotificationSourceAccess {

    private final ComplaintRepository complaints;
    private final ComplaintVisibility visibility;
    private final ComplaintHandlers handlers;

    ComplaintSourceAccess(ComplaintRepository complaints, ComplaintVisibility visibility, ComplaintHandlers handlers) {
        this.complaints = complaints;
        this.visibility = visibility;
        this.handlers = handlers;
    }

    @Override
    public Set<String> sourceKinds() {
        return Set.of(ComplaintNotificationTypes.COMPLAINT, ComplaintNotificationTypes.COMPLAINT_LIST);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean available(UUID memberId, Source source) {
        if (source.kind().equals(ComplaintNotificationTypes.COMPLAINT_LIST)) {
            return handlers.isHandler(memberId);
        }
        return complaints.findById(source.id()).filter(c -> visibility.viewsOf(Set.of(memberId), c).containsKey(memberId)).isPresent();
    }
}
