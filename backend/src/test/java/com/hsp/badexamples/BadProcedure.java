package com.hsp.badexamples;

import org.springframework.data.jpa.repository.query.Procedure;

/** SEC-22 G07: a stored procedure through Spring Data {@code @Procedure}. Plain interface, never created. */
public interface BadProcedure {
    @Procedure(procedureName = "set_config")
    String setConfig(String name, String value, boolean local);
}
