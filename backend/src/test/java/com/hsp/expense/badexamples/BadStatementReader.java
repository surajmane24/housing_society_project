package com.hsp.expense.badexamples;

import com.hsp.statement.entity.StatementLine;

/** F-012.1 (D-1, AC-11.4): a module that reads a line of a bank statement past its own module. */
public class BadStatementReader {

    public String text(StatementLine line) {
        return line.getBankText();
    }
}
