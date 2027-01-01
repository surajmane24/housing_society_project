package com.hsp.statement.entity;

/** How the money came, from the words of the bank text (design 5.3). Only a {@code TRANSFER} can be recorded from a statement (D-16). */
public enum LineKind { TRANSFER, CHEQUE, CASH }
