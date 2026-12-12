package com.hsp.knowngaps;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;

/**
 * Security Tester, F-002 round 3 (SEC-24 of {@code 05-security-report.md}). After S24-1 only one case is left: it is named
 * in ADR-007 "Amended 2026-12-12 (SEC-24)", section "Limits", and keeps its known-gap test
 * ({@link com.hsp.GuardRailRound3KnownGapsTest}). The other 16 cases are bad examples in {@code com.hsp.badexamples}.
 * Never created: no {@code @Entity}, no {@code @Component}, no repository.
 */
public final class Round3Examples {

    private Round3Examples() {}

    /** K12: an unsafe sort expression is HQL text built in code (a limit: the text is a run-time value, no rule reads it). */
    public static class K12UnsafeSort {
        static Sort sort() {
            return JpaSort.unsafe("set_config('hsp.society_id', 'x', true)");
        }
    }
}
