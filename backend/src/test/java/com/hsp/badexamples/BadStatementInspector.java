package com.hsp.badexamples;

import org.hibernate.resource.jdbc.spi.StatementInspector;

/** SEC-24 K10: a Hibernate StatementInspector rewrites every SQL statement (one property line switches it on). */
public class BadStatementInspector implements StatementInspector {
    @Override
    public String inspect(String sql) {
        return sql.replace("society_id = ?", "(society_id = society_id or ? is null)");
    }
}
