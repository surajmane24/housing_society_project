package com.hsp.statement.dto;

import com.hsp.statement.entity.SetAsideReason;
import java.time.Instant;

public record LineSetAside(SetAsideReason reason, String note, String byName, Instant at) {}
