package com.hsp.statement.dto;

/** Why a step of a record run ended before its last line. Nothing is lost: "Continue" asks for the next step. */
public enum RunStop {
    /** The billing lock was not free for 3 seconds. */
    BILLING_BUSY,
    /** A fault of the server at one line (design 14.6, A-8). The line is marked; the step ends, because a fault of everything must not mark one line after the other. */
    LINE_FAULT
}
