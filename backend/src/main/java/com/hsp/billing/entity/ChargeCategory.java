package com.hsp.billing.entity;

/** What a one-time charge is for (F-006 BR-7): a label and a filter, it changes no calculation. Stored as text; F-015 adds its own value with the two CHECKs of V20. */
public enum ChargeCategory { REPAIRS, EVENT, FINE, OTHER }
