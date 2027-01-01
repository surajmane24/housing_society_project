package com.hsp.statement.entity;

/** What a record run did with a line. {@code ALREADY_DONE}: somebody else recorded it meanwhile, which is no failure. */
public enum RunOutcome { RECORDED, ALREADY_DONE, FAILED }
