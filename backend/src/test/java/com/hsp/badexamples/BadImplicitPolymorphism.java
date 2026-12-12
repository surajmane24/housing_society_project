package com.hsp.badexamples;

import java.util.List;
import org.springframework.data.jpa.repository.Query;

/** SEC-22 G12: a query over the shared superclass reads every entity below it without naming Person. */
public interface BadImplicitPolymorphism {
    @Query("select a from com.hsp.common.entity.AuditedEntity a")
    List<Object> everyAuditedRow();
}
