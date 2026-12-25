package com.hsp.complaint.service;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.HandlerComplaintListItem;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.HandlerPerson;
import com.hsp.complaint.dto.ResidentComplaintListItem;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The reads of complaints (F-009 design 3.1). The resident methods return resident types only, the handler methods handler types only (R-5). */
@Service
@Transactional(readOnly = true)
public class ComplaintQueryService {

    private final ComplaintVisibility visibility;
    private final ResidentComplaintViews residentViews;
    private final HandlerComplaintViews handlerViews;

    ComplaintQueryService(ComplaintVisibility visibility, ResidentComplaintViews residentViews, HandlerComplaintViews handlerViews) {
        this.visibility = visibility;
        this.residentViews = residentViews;
        this.handlerViews = handlerViews;
    }

    /** AC-4.1, AC-4.6. */
    public PageResponse<ResidentComplaintListItem> mine(CurrentUser caller, PageQuery page) {
        Page<Complaint> found = visibility.mine(caller, PageRequest.of(page.page(), page.size()));
        return answer(found, residentViews.listItems(found.getContent()));
    }

    /** AC-4.3: the resident view, also for a handler who raised it himself. */
    public ResidentComplaintView openMine(CurrentUser caller, UUID id) {
        return residentViews.view(visibility.find(caller, id, View.RAISER));
    }

    /** AC-6.1. */
    public PageResponse<HandlerComplaintListItem> all(CurrentUser caller, PageQuery page) {
        Page<Complaint> found = visibility.all(caller, PageRequest.of(page.page(), page.size()));
        return answer(found, handlerViews.listItems(found.getContent()));
    }

    /** AC-6.5. */
    public HandlerComplaintView open(CurrentUser caller, UUID id) {
        Complaint c = visibility.find(caller, id, View.HANDLER);
        return handlerViews.view(c, visibility.isRaiser(caller, c));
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
