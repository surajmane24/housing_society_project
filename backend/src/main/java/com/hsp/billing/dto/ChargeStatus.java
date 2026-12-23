package com.hsp.billing.dto;

/** Read from the bills of a one-time charge, never stored (F-006 C-3): no cancelled bill, some, or no live bill left. */
public enum ChargeStatus { ISSUED, PARTLY_CANCELLED, CANCELLED }
