package com.hsp.statement.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** An uploaded statement (US-6, US-10). {@code lines} are its money-in lines that were new; {@code alreadyKnownAtUpload} came in an earlier file. */
public record Statement(UUID id, BankAccountRef bankAccount, LocalDate periodFrom, LocalDate periodTo, String fileName, String uploadedByName, Instant uploadedAt, long lines, BigDecimal linesSum,
        int alreadyKnownAtUpload, StatementCounts counts, ReadyToRecord ready, long version) {}
