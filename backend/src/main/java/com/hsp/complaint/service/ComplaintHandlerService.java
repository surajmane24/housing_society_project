package com.hsp.complaint.service;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintAssigneeForm;
import com.hsp.complaint.dto.ComplaintCategoryForm;
import com.hsp.complaint.dto.ComplaintReopenForm;
import com.hsp.complaint.dto.ComplaintResolveForm;
import com.hsp.complaint.dto.ComplaintStepForm;
import com.hsp.complaint.dto.ComplaintWorkForm;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.service.ComplaintRules.Text;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.service.ComplaintSteps.Opened;
import com.hsp.complaint.service.ComplaintSteps.Request;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a handler does with a complaint (US-7, US-8; design 5.4.2, H5 to H10). One transaction each: the change, its line in the history and its audit row, or
 * nothing. A value that is there already changes nothing: no line, no new version.
 */
@Service
public class ComplaintHandlerService {

    private final ComplaintSteps steps;
    private final ComplaintVisibility visibility;
    private final ComplaintHandlers handlers;
    private final HandlerComplaintViews views;
    private final ComplaintAudit audit;
    private final ComplaintNotifications notifications;

    ComplaintHandlerService(ComplaintSteps steps, ComplaintVisibility visibility, ComplaintHandlers handlers, HandlerComplaintViews views, ComplaintAudit audit, ComplaintNotifications notifications) {
        this.steps = steps;
        this.visibility = visibility;
        this.handlers = handlers;
        this.views = views;
        this.audit = audit;
        this.notifications = notifications;
    }

    /** AC-7.1, AC-7.2. The status stays. */
    @Transactional
    public HandlerComplaintView assign(CurrentUser caller, UUID id, String key, ComplaintAssigneeForm form) {
        return step(caller, id, Action.ASSIGN, form.stateVersion(), Request.of(key, "ASSIGN", id, caller, form.memberId()), s -> {
            Complaint c = s.complaint();
            UUID to = form.memberId();
            if (to != null && !handlers.isHandler(to)) {
                throw ComplaintRules.refused("memberId", "validation.invalid"); // one answer for every reason (AC-7.4)
            }
            if (Objects.equals(to, c.getAssigneeMemberId())) {
                return;
            }
            c.assign(to, caller.memberId(), s.now());
            ComplaintEntry e = to == null ? s.entry(EntryKind.UNASSIGNED) : s.entry(EntryKind.ASSIGNED).assignee(to);
            steps.save(s, e);
            audit.assigned(c);
            if (to != null) {
                notifications.assigned(c, e);
            }
        });
    }

    /** AC-7.3. The text itself is on the complaint only, not in the history. */
    @Transactional
    public HandlerComplaintView giveWorkTo(CurrentUser caller, UUID id, String key, ComplaintWorkForm form) {
        String text = ComplaintRules.require(form.stateVersion(), Text.WORK_GIVEN_TO, "text", form.text());
        return step(caller, id, Action.WORK_GIVEN_TO, form.stateVersion(), Request.of(key, "WORK_GIVEN_TO", id, caller, text), s -> {
            Complaint c = s.complaint();
            if (Objects.equals(text, c.getWorkGivenTo())) {
                return;
            }
            c.giveWorkTo(text);
            steps.forgetRequests(c, EntryKind.WORK_GIVEN_CHANGED); // the text before this one is gone
            steps.save(s, s.entry(EntryKind.WORK_GIVEN_CHANGED));
            audit.workGivenChanged(c);
        });
    }

    /** AC-8.1. */
    @Transactional
    public HandlerComplaintView start(CurrentUser caller, UUID id, String key, ComplaintStepForm form) {
        return step(caller, id, Action.START, form.stateVersion(), Request.of(key, "START", id, caller), s -> {
            s.complaint().start(s.now());
            ComplaintEntry e = s.entry(EntryKind.STARTED);
            steps.save(s, e);
            audit.started(s.complaint());
            notifications.statusChanged(s.complaint(), e);
        });
    }

    /** AC-8.2, AC-13.5. */
    @Transactional
    public HandlerComplaintView resolve(CurrentUser caller, UUID id, String key, ComplaintResolveForm form) {
        String note = ComplaintRules.require(form.stateVersion(), Text.RESOLUTION_NOTE, "note", form.note());
        return step(caller, id, Action.RESOLVE, form.stateVersion(), Request.of(key, "RESOLVE", id, caller, note), s -> {
            Complaint c = s.complaint();
            boolean met = !s.now().isAfter(c.getSolveBy());
            c.resolve(s.now());
            ComplaintEntry e = s.entry(EntryKind.RESOLVED).text(note).target(c.getSolveBy(), met);
            steps.save(s, e);
            audit.resolved(c, met);
            notifications.statusChanged(c, e);
        });
    }

    /** AC-8.4: it was resolved by mistake; does not count for the limit of the raiser. */
    @Transactional
    public HandlerComplaintView reopen(CurrentUser caller, UUID id, String key, ComplaintReopenForm form) {
        String reason = ComplaintRules.require(form.stateVersion(), Text.HANDLER_REOPEN_REASON, "reason", form.reason());
        return step(caller, id, Action.REOPEN, form.stateVersion(), Request.of(key, "REOPEN", id, caller, reason), s -> {
            Complaint c = s.complaint();
            c.reopen(ActorSide.HANDLER, s.now(), ComplaintTargetTimes.solveBy(s.now(), ComplaintTargets.rule(c.getCategory()).solveDays()));
            ComplaintEntry e = s.entry(EntryKind.REOPENED_BY_HANDLER).text(reason).target(c.getSolveBy(), null);
            steps.save(s, e);
            audit.reopened(c, ActorSide.HANDLER);
            notifications.statusChanged(c, e);
        });
    }

    /** AC-8.5, AC-13.6: each target is worked out again from its own start; "Answer by" only while nobody has answered. */
    @Transactional
    public HandlerComplaintView changeCategory(CurrentUser caller, UUID id, String key, ComplaintCategoryForm form) {
        List<FieldViolation> v = new ArrayList<>();
        ComplaintRules.checkStateVersion(v, form.stateVersion());
        ComplaintCategory category = ComplaintRules.category(v, form.category());
        ComplaintRules.require(v);
        return step(caller, id, Action.CHANGE_CATEGORY, form.stateVersion(), Request.of(key, "CATEGORY", id, caller, category), s -> {
            Complaint c = s.complaint();
            ComplaintCategory old = c.getCategory();
            if (category == old) {
                return;
            }
            ComplaintTargets.Rule target = ComplaintTargets.rule(category);
            Instant answerBy = c.getFirstAnswerAt() == null ? ComplaintTargetTimes.answerBy(c.getRaisedAt(), target.answerHours()) : c.getAnswerBy();
            c.changeCategory(category, answerBy, ComplaintTargetTimes.solveBy(c.getSolveFrom(), target.solveDays()));
            steps.save(s, s.entry(EntryKind.CATEGORY_CHANGED).category(old, category));
            audit.categoryChanged(c, old);
        });
    }

    private HandlerComplaintView step(CurrentUser caller, UUID id, Action action, Long stateVersion, Request request, Consumer<Opened> change) {
        ComplaintRules.requireStateVersion(stateVersion);
        Opened s = steps.open(caller, id, View.HANDLER, request);
        if (!s.repeated()) {
            ComplaintSteps.requireVersion(s.complaint().getStateVersion(), stateVersion);
            ComplaintSteps.requirePossible(action, s);
            change.accept(s);
        }
        return views.view(s.complaint(), visibility.isRaiser(caller, s.complaint()), caller.memberId());
    }
}
