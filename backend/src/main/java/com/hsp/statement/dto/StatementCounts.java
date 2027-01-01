package com.hsp.statement.dto;

/**
 * The lines of a statement by state, counted at each request.
 *
 * @param noMatch with "Date not allowed" (N-12)
 * @param done {@code recorded + alreadyRecorded}
 * @param open {@code matched + check + noMatch}
 */
public record StatementCounts(long matched, long check, long noMatch, long done, long setAside, long recorded, long alreadyRecorded, long open) {}
