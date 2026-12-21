package com.hsp.billing.entity;

/** How late fee is worked out (F-005 BR-12). OFF is only a setting; a bill carries SIMPLE_INTEREST or FIXED_AMOUNT, or no rule at all. */
public enum LateFeeMethod { OFF, SIMPLE_INTEREST, FIXED_AMOUNT }
