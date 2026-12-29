package com.hsp.common.export;

import java.sql.SQLException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.TransactionTimedOutException;

/** Whether an error is the end of a time limit (B-083): the one of the transaction, seen before the next statement, or a statement that the database cancelled. */
final class TimeLimitReached {

    private static final String CANCELLED = "57014";

    private TimeLimitReached() {}

    static boolean in(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof TransactionTimedOutException || t instanceof QueryTimeoutException || t instanceof jakarta.persistence.QueryTimeoutException
                    || t instanceof SQLException sql && CANCELLED.equals(sql.getSQLState())
                    || t instanceof org.hibernate.TransactionException && String.valueOf(t.getMessage()).contains("timeout expired")) {
                return true;
            }
        }
        return false;
    }
}
