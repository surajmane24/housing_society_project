package com.hsp.expense.controller;

import com.hsp.common.web.RequestBodyLimit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The JSON bodies of expenses are small: a larger one is refused before it is read (AC-9.7, B-051). The uploads ({@code /expense-files}) are
 * multipart and have the limits of Spring.
 */
@Configuration
class ExpenseRequestLimits {

    static final long MAX_BYTES = 16 * 1024;

    @Bean
    RequestBodyLimit expenseBodyLimit() {
        return new RequestBodyLimit("/api/v1/expenses/**", MAX_BYTES);
    }

    @Bean
    RequestBodyLimit expenseSettingsBodyLimit() {
        return new RequestBodyLimit("/api/v1/expense-settings", MAX_BYTES);
    }
}
