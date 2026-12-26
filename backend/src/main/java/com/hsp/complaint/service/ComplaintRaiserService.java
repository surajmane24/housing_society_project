package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintRatingForm;
import com.hsp.complaint.dto.MyComplaintConfirmForm;
import com.hsp.complaint.dto.MyComplaintNotSolvedForm;
import com.hsp.complaint.dto.MyComplaintWithdrawForm;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.service.ComplaintRules.Rating;
import com.hsp.complaint.service.ComplaintRules.Text;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.service.ComplaintSteps.Opened;
import com.hsp.complaint.service.ComplaintSteps.Request;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the raiser does with his complaint (US-9, US-12; design 5.4.2, R5 to R8), also when he is a handler. He sends {@code statusVersion}: a step he must not see
 * never refuses him, a change of the status always does (design 0.7).
 */
@Service
public class ComplaintRaiserService {

    private final ComplaintSteps steps;
    private final ComplaintVisibility visibility;
    private final ResidentComplaintViews views;
    private final ComplaintAudit audit;
    private final ComplaintNotifications notifications;

    ComplaintRaiserService(ComplaintSteps steps, ComplaintVisibility visibility, ResidentComplaintViews views, ComplaintAudit audit, ComplaintNotifications notifications) {
        this.steps = steps;
        this.visibility = visibility;
        this.views = views;
        this.audit = audit;
        this.notifications = notifications;
    }

    /** AC-9.2, with the rating in the same step or without. */
    @Transactional
    public ResidentComplaintView confirm(CurrentUser caller, UUID id, String key, MyComplaintConfirmForm form) {
        visibility.requireResident(caller); // a person without a flat learns nothing about the form
        List<FieldViolation> v = new ArrayList<>();
        ComplaintRules.checkStatusVersion(v, form.statusVersion());
        Rating rating = form.rating() == null ? null : ComplaintRules.rating(v, "rating.", form.rating().stars(), form.rating().text());
        ComplaintRules.require(v);
        Request request = rating == null ? Request.of(key, "CONFIRM", id, caller) : Request.of(key, "CONFIRM", id, caller, rating.stars(), rating.text());
        return step(caller, id, Action.CONFIRM, form.statusVersion(), request, s -> {
            s.complaint().close(ClosedHow.CONFIRMED, s.now());
            steps.save(s, s.entry(EntryKind.CONFIRMED));
            audit.confirmed(s.complaint());
            if (rating != null) {
                s.complaint().rate(rating.stars(), rating.text(), s.now());
                steps.saveMore(s.entry(EntryKind.RATED));
                audit.rated(s.complaint());
            }
        });
    }

    /** AC-9.3, AC-13.5. The assignee stays. */
    @Transactional
    public ResidentComplaintView notSolved(CurrentUser caller, UUID id, String key, MyComplaintNotSolvedForm form) {
        visibility.requireResident(caller);
        String reason = ComplaintRules.requireForRaiser(form.statusVersion(), Text.NOT_SOLVED_REASON, "reason", form.reason());
        return step(caller, id, Action.NOT_SOLVED, form.statusVersion(), Request.of(key, "NOT_SOLVED", id, caller, reason), s -> {
            Complaint c = s.complaint();
            if (!ComplaintStatusPolicy.mayReopen(c.getStatus(), c.getRaiserReopenCount())) {
                throw new HspException(ErrorCode.COMPLAINT_REOPEN_LIMIT, "The raiser reopened it as often as he may", List.of(), ComplaintNumbers.text(c.getNumber()));
            }
            c.reopen(ActorSide.RAISER, s.now(), ComplaintTargetTimes.solveBy(s.now(), ComplaintTargets.rule(c.getCategory()).solveDays()));
            ComplaintEntry e = s.entry(EntryKind.REOPENED_BY_RAISER).text(reason).target(c.getSolveBy(), null);
            steps.save(s, e);
            audit.reopened(c, ActorSide.RAISER);
            notifications.statusChanged(c, e);
        });
    }

    /** AC-9.4. */
    @Transactional
    public ResidentComplaintView withdraw(CurrentUser caller, UUID id, String key, MyComplaintWithdrawForm form) {
        visibility.requireResident(caller);
        String reason = ComplaintRules.requireForRaiser(form.statusVersion(), Text.WITHDRAW_REASON, "reason", form.reason());
        return step(caller, id, Action.WITHDRAW, form.statusVersion(), Request.of(key, "WITHDRAW", id, caller, reason), s -> {
            s.complaint().close(ClosedHow.WITHDRAWN, s.now());
            ComplaintEntry e = s.entry(EntryKind.WITHDRAWN).text(reason);
            steps.save(s, e);
            audit.withdrawn(s.complaint());
            notifications.statusChanged(s.complaint(), e);
        });
    }

    /** AC-12.1 to AC-12.3: after the closing; once, also for two requests at the same moment, because both need the row. */
    @Transactional
    public ResidentComplaintView rate(CurrentUser caller, UUID id, String key, ComplaintRatingForm form) {
        visibility.requireResident(caller);
        List<FieldViolation> v = new ArrayList<>();
        Rating rating = ComplaintRules.rating(v, "", form.stars(), form.text());
        ComplaintRules.require(v);
        Opened s = steps.open(caller, id, View.RAISER, Request.of(key, "RATE", id, caller, rating.stars(), rating.text()));
        Complaint c = s.complaint();
        if (!s.repeated()) {
            if (c.getRatedAt() != null) {
                throw new HspException(ErrorCode.COMPLAINT_ALREADY_RATED, "The complaint has a rating");
            }
            if (!ComplaintStatusPolicy.mayRate(c.getStatus(), c.getClosedHow(), c.getClosedAt(), false, s.now())) {
                throw new HspException(ErrorCode.COMPLAINT_RATING_NOT_POSSIBLE, "The complaint cannot be rated now");
            }
            c.rate(rating.stars(), rating.text(), s.now());
            steps.save(s, s.entry(EntryKind.RATED));
            audit.rated(c);
        }
        return views.view(c, caller.memberId());
    }

    private ResidentComplaintView step(CurrentUser caller, UUID id, Action action, long statusVersion, Request request, Consumer<Opened> change) {
        Opened s = steps.open(caller, id, View.RAISER, request);
        if (!s.repeated()) {
            ComplaintSteps.requireVersion(ResidentComplaintViews.statusVersion(s.complaint()), statusVersion);
            ComplaintSteps.requirePossible(action, s);
            change.accept(s);
        }
        return views.view(s.complaint(), caller.memberId());
    }
}
