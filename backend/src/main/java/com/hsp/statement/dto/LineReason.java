package com.hsp.statement.dto;

import com.hsp.statement.matching.Sign;

/** Why HSP means a flat. {@code detail}: the label, the number of the flat or the bill number that the sign found; null for the others. */
public record LineReason(Sign sign, String detail) {}
