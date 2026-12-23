package com.hsp.billing.entity;

/** Stored as text (F-004 design 4.5). ONE_TIME (F-006): the bill of a one-time charge; it has no bill run and no billing month (V20 {@code ck_bill_kind_shape}). */
public enum BillKind { MONTHLY, ONE_TIME }
