package com.hsp.badexamples;

import org.hibernate.Session;

/** Case 5: Hibernate createStoredProcedureCall. */
public class BadStoredProcedureCall {
    private Session session;

    void run() {
        session.createStoredProcedureCall("p");
    }
}
