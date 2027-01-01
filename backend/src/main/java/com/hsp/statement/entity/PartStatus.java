package com.hsp.statement.entity;

/** {@code PLANNED}: no payment yet. {@code REVERSED_MISTAKE}: the part is open again (AC-9.1); {@code REVERSED_FAILED}: it stays recorded, with a mark (AC-9.2). */
public enum PartStatus { PLANNED, RECORDED, REVERSED_MISTAKE, REVERSED_FAILED }
