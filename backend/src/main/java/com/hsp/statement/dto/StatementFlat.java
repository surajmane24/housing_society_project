package com.hsp.statement.dto;

import java.util.UUID;

/** @param label null when the flat was deleted */
public record StatementFlat(UUID id, String label) {}
