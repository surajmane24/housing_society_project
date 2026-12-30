package com.hsp.expense.service;

import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationTypeDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Notification types of the approval (F-007 US-8, design 8.1), contributed to F-010 under "Committee alerts". Who gets them is decided by
 * {@link ExpenseNotificationAudience}; the Templates are in {@code notifications*.properties}. No reason, no file and no link is in any text.
 */
@Configuration
public class ExpenseNotificationTypes {

    public static final String EXPENSE_APPROVAL_NEEDED = "EXPENSE_APPROVAL_NEEDED";
    public static final String EXPENSE_DECIDED = "EXPENSE_DECIDED";
    /** B-060 (default D-2): somebody switched "Expenses need approval by a second person". No e-mail. */
    public static final String EXPENSE_APPROVAL_SWITCHED = "EXPENSE_APPROVAL_SWITCHED";
    /** The Source kind: "Open" leads to the expense. */
    public static final String SOURCE_KIND = "EXPENSE";

    private static final Channel[] ALL = {Channel.IN_APP, Channel.PUSH, Channel.EMAIL};

    @Bean
    public NotificationTypeDefinition expenseApprovalNeededType() {
        return NotificationTypeDefinition.of(EXPENSE_APPROVAL_NEEDED, Categories.COMMITTEE_ALERTS).channels(ALL).placeholders("vendor", "amount", "category").build();
    }

    @Bean
    public NotificationTypeDefinition expenseDecidedType() {
        return NotificationTypeDefinition.of(EXPENSE_DECIDED, Categories.COMMITTEE_ALERTS).channels(ALL).placeholders("decision", "vendor", "amount", "hint").build();
    }

    @Bean
    public NotificationTypeDefinition expenseApprovalSwitchedType() {
        return NotificationTypeDefinition.of(EXPENSE_APPROVAL_SWITCHED, Categories.COMMITTEE_ALERTS).channels(Channel.IN_APP, Channel.PUSH).placeholders("who", "state", "when", "effect")
                .build();
    }
}
