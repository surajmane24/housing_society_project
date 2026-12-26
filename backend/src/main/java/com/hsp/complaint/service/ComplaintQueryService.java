package com.hsp.complaint.service;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import com.hsp.complaint.dto.HandlerComplaintListItem;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.HandlerListQuery;
import com.hsp.complaint.dto.HandlerPerson;
import com.hsp.complaint.dto.MyComplaintsShown;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.hsp.notification.api.NotificationReadState;
import com.hsp.notification.api.Source;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The reads of complaints (F-009 design 3.1). The resident methods return resident types only, the handler methods handler types only (R-5). */
@Service
@Transactional(readOnly = true)
public class ComplaintQueryService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "raisedAt");

    private final ComplaintVisibility visibility;
    private final ResidentComplaintViews residentViews;
    private final HandlerComplaintViews handlerViews;
    private final ComplaintSpecifications specifications;
    private final ComplaintFigures figures;
    private final ComplaintHandlers handlers;
    private final NotificationReadState inbox;

    ComplaintQueryService(ComplaintVisibility visibility, ResidentComplaintViews residentViews, HandlerComplaintViews handlerViews, ComplaintSpecifications specifications, ComplaintFigures figures,
            ComplaintHandlers handlers, NotificationReadState inbox) {
        this.visibility = visibility;
        this.residentViews = residentViews;
        this.handlerViews = handlerViews;
        this.specifications = specifications;
        this.figures = figures;
        this.handlers = handlers;
        this.inbox = inbox;
    }

    /** AC-4.1, AC-4.2, AC-4.6: always newest raised first. */
    public PageResponse<ResidentComplaintListItem> mine(CurrentUser caller, MyComplaintsShown show, String q, PageQuery page) {
        visibility.requireResident(caller);
        String search = ComplaintRules.require(ComplaintRules.Text.SEARCH, "q", q);
        Page<Complaint> found = visibility.mine(caller, show.statuses(), search, PageRequest.of(page.page(), page.size()));
        return answer(found, residentViews.listItems(found.getContent()));
    }

    /** AC-4.3: the resident view, also for a handler who raised it himself. */
    @Transactional
    public ResidentComplaintView openMine(CurrentUser caller, UUID id) {
        Complaint c = visibility.find(caller, id, View.RAISER);
        markRead(caller, c);
        return residentViews.view(c, caller.memberId());
    }

    /** AC-6.1 to AC-6.3: newest first unless another order is asked for. */
    public PageResponse<HandlerComplaintListItem> all(CurrentUser caller, HandlerListQuery query, PageQuery page) {
        ComplaintListFilter filter = ComplaintListFilter.of(query);
        Page<Complaint> found = visibility.all(caller, specifications.of(filter, caller.memberId()), page.toPageable(Map.of(), NEWEST_FIRST, "id"));
        return answer(found, handlerViews.listItems(found.getContent()));
    }

    /** AC-6.5. */
    @Transactional
    public HandlerComplaintView open(CurrentUser caller, UUID id) {
        Complaint c = visibility.find(caller, id, View.HANDLER);
        markRead(caller, c);
        return handlerViews.view(c, visibility.isRaiser(caller, c), caller.memberId());
    }

    /** AC-4.8, R-13: his own Inbox items about it are Read, so a push that is still held is not sent. That is all these two reads write. */
    private void markRead(CurrentUser caller, Complaint c) {
        inbox.markRead(caller.memberId(), Source.of(ComplaintNotificationTypes.COMPLAINT, c.getId()));
    }

    /** AC-6.4. */
    public HandlerComplaintFigures figures() {
        return figures.now(handlers.current().keySet());
    }

    /** AC-7.1. */
    public List<HandlerPerson> handlers() {
        return handlerViews.assignable();
    }

    /** The page of {@code found} with the items built from its content, in the same order. */
    private static <T> PageResponse<T> answer(Page<Complaint> found, List<T> items) {
        return new PageResponse<>(items, found.getNumber(), found.getSize(), found.getTotalElements());
    }
}
