package com.hsp.badexamples;

import org.springframework.jdbc.core.JdbcOperations;

/** Case 1: JdbcOperations, an interface of Spring JDBC that the old rule did not list. */
public class BadJdbcOperations {
    private JdbcOperations ops;
}
