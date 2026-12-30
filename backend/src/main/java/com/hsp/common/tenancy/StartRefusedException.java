package com.hsp.common.tenancy;

/** The server must not start with this database. The message is one line for the operator: no value, no password, no address. */
public class StartRefusedException extends IllegalStateException {

    public StartRefusedException(String line) {
        super(line);
    }

    public StartRefusedException(String line, Throwable cause) {
        super(line, cause);
    }
}
