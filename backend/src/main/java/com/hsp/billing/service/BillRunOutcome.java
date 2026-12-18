package com.hsp.billing.service;

/** What a system run did (design 5.5). {@code BUSY}: somebody holds the billing lock, nothing was recorded; try at the next check. */
public enum BillRunOutcome { DONE, FAILED, BUSY }
