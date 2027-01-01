package com.hsp.statement.dto;

import com.hsp.statement.matching.LineReadiness;
import java.math.BigDecimal;

/** AC-5.7: what the money does to the dues of the flat, after the ticked lines of this statement that come before it. */
public record LineEffect(BigDecimal duesNow, LineReadiness.EffectKind kind, BigDecimal amount) {}
