package com.hsp.testrecord.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TestRecordDto(UUID id, String name, BigDecimal amount, long version, Instant createdAt, String createdBy,
        Instant updatedAt, String updatedBy) {}
