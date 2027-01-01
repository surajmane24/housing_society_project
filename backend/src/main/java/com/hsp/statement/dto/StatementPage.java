package com.hsp.statement.dto;

import java.util.List;

/** @param gaps of all statements the filter finds, not only of this page */
public record StatementPage(List<Statement> items, List<StatementGap> gaps, int page, int size, long totalItems) {}
