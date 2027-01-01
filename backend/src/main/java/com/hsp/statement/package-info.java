/**
 * Bank statements (F-012.1, ADR-020): a Treasurer uploads the statement of a bank account, HSP finds the flat behind each line of money in, a person checks and presses
 * "Record". Money is written only by {@code PaymentService.record} of billing, never here. No other module uses this one (guard rail {@code STATEMENT_STAYS_ALONE}).
 * A text of the bank, a payer, a UPI ID, a reference or an amount of a line never goes into a log, an exception text, an audit row or an address.
 */
package com.hsp.statement;
