package com.hsp.badexamples;

import com.hsp.common.tenancy.DatabaseSocietyBinder;
import java.sql.Connection;

/** F-024 G-F24-1: binds the society outside com.hsp.common.tenancy. */
public class BadSocietyBinding {
    private DatabaseSocietyBinder binder;

    void bind(Connection connection) throws Exception {
        binder.bindCurrentSociety(connection);
    }
}
