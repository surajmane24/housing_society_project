package com.hsp.badexamples;

import org.hibernate.annotations.Formula;

/** Case 7: SQL in @Formula (no @Entity, so Hibernate never sees it). */
public class BadFormulaEntity {
    @Formula("(select count(*) from person)")
    private int everyone;
}
