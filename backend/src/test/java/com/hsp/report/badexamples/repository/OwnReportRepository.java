package com.hsp.report.badexamples.repository;

/** A repository of the reports themselves; there must be none (F-012, ADR-018). */
public interface OwnReportRepository {
    long count();
}
