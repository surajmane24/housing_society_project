package com.hsp.statement.dto;

import java.util.UUID;

/** The bank account of a statement, also one that is switched off now. */
public record BankAccountRef(UUID id, String name, String last4) {}
