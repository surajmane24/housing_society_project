package com.hsp.complaint.service;

import com.hsp.common.security.Role;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationTypeDefinition;
import java.util.EnumSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Category "Complaints" and its six Notification types (F-009 US-14, design 8.2), contributed to F-010: in the inbox and by push, never by e-mail, always
 * Normal (C-4). The Category is not relation-bound and no request names a flat: an item with a flat is hidden from everybody who does not live there, so
 * from most handlers (D-6). The Templates are in {@code notifications*.properties}.
 *
 * <p><b>No Placeholder of these types ever gets a text of a person, a name, a flat or a place</b> (AC-14.7): a push is read on a locked phone.
 */
@Configuration
public class ComplaintNotificationTypes {

    public static final String CATEGORY = "COMPLAINTS";
    public static final String COMPLAINT_RAISED = "COMPLAINT_RAISED";
    public static final String COMPLAINT_ASSIGNED = "COMPLAINT_ASSIGNED";
    public static final String COMPLAINT_STATUS_CHANGED = "COMPLAINT_STATUS_CHANGED";
    public static final String COMPLAINT_COMMENT_ADDED = "COMPLAINT_COMMENT_ADDED";
    public static final String COMPLAINT_SLA_DUE = "COMPLAINT_SLA_DUE";
    public static final String COMPLAINT_OVERDUE_SUMMARY = "COMPLAINT_OVERDUE_SUMMARY";

    /** The Source kind: "Open" leads to the complaint. */
    public static final String COMPLAINT = "COMPLAINT";
    /** "Open" leads to the list of what is past its target; the id is the society. */
    public static final String COMPLAINT_LIST = "COMPLAINT_LIST";

    // Placeholders a Template shows
    static final String NUMBER = "number";
    static final String CATEGORY_NAME = "category";
    static final String WHAT = "what";
    static final String LAST_DAY = "lastDay";
    static final String COUNT = "count";
    // and those that only tell the audience what the request is about: no Template uses them
    /** The entry that caused the message: it knows who did it. */
    static final String ENTRY = "entry";
    /** {@code ComplaintMessageKeys.Direction} of a comment. */
    static final String TO = "to";
    /** The key of a reminder, which names its kind and its target. */
    static final String REMINDER = "reminder";

    /** Everybody finds the switch in the own settings (AC-14.1). */
    @Bean
    public NotificationCategory complaintsCategory() {
        return NotificationCategory.of(CATEGORY, false, true, EnumSet.allOf(Role.class));
    }

    @Bean
    public NotificationTypeDefinition complaintRaisedType() {
        return type(COMPLAINT_RAISED, NUMBER, CATEGORY_NAME);
    }

    @Bean
    public NotificationTypeDefinition complaintAssignedType() {
        return type(COMPLAINT_ASSIGNED, NUMBER, ENTRY);
    }

    @Bean
    public NotificationTypeDefinition complaintStatusChangedType() {
        return type(COMPLAINT_STATUS_CHANGED, NUMBER, WHAT, LAST_DAY, ENTRY);
    }

    @Bean
    public NotificationTypeDefinition complaintCommentAddedType() {
        return type(COMPLAINT_COMMENT_ADDED, NUMBER, ENTRY, TO);
    }

    @Bean
    public NotificationTypeDefinition complaintSlaDueType() {
        return type(COMPLAINT_SLA_DUE, NUMBER, CATEGORY_NAME, WHAT, REMINDER);
    }

    @Bean
    public NotificationTypeDefinition complaintOverdueSummaryType() {
        return builder(COMPLAINT_OVERDUE_SUMMARY, COUNT).pluralBy(COUNT).build();
    }

    private static NotificationTypeDefinition type(String code, String... placeholders) {
        return builder(code, placeholders).build();
    }

    private static NotificationTypeDefinition.Builder builder(String code, String... placeholders) {
        return NotificationTypeDefinition.of(code, CATEGORY).channels(Channel.IN_APP, Channel.PUSH).placeholders(placeholders);
    }
}
