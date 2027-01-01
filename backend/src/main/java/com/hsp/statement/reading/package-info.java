/**
 * Reading a bank statement (F-012.1 design 5.2): a table of cells becomes rows with a date, a text, money in and money out. Pure: no database, no clock, no logger and no
 * exception text with a cell. It knows nothing of flats and payments; {@code com.hsp.statement.matching} knows nothing of files and columns.
 */
package com.hsp.statement.reading;
