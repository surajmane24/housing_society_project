package com.hsp.statement.dto;

import java.util.List;

/** One of at most three flats a line may be for, the best first. */
public record LineSuggestion(StatementFlat flat, List<LineReason> reasons) {}
