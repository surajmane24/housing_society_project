package com.hsp.statement.reading;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * The words that decide how a statement is read: data in {@code statement/statement-words.json}, not code. They are a guess until real statements were seen (Q12); T-19
 * changes this file.
 *
 * @param headings the words of a heading for each field, the best first; small letters, without dots
 * @param electronic the first word of the text that is on this list, on {@code cheque} or on {@code cash} says what the line is. {@code TRANSFER} is not here: a cheque of the same
 *     bank is credited "by transfer"
 * @param noPayerName words that are never the name of a payer
 * @param labelWords words that may stand beside a flat label of one letter or of one or two digits: after them {@code B 302} is a flat and not the initial of a payer
 * @param flatWords words in front of a label whose wing is a number: {@code FLAT 1-12} is no day and month
 * @param wingWords words beside which a letter or a number is a wing
 * @param countWords what stands behind a number that counts something: {@code 2-3 MONTHS}
 * @param joinWords what is behind them belongs to the payment too: {@code A-101 AND 102}
 * @param moneyBack the money came back to the society; it is no payment of a flat
 * @param shortForms {@code A/C 101} is an account, not flat C-101
 */
public record StatementWords(Map<Field, List<String>> headings, List<String> credit, List<String> debit, List<String> accountNumber, List<String> total, List<String> cheque,
        List<String> cash, List<String> electronic, List<String> upi, List<String> noPayerName, List<String> labelWords, List<String> flatWords, List<String> wingWords, List<String> countWords,
        List<String> joinWords, List<String> moneyBack, List<String> shortForms) {

    /** The fields of a statement. {@code AMOUNT} with {@code DR_CR} is for a file with one amount column. */
    public enum Field { date, text, moneyIn, moneyOut, reference, balance, amount, drCr }

    public static final StatementWords ALL = load();

    private static StatementWords load() {
        try (InputStream in = StatementWords.class.getResourceAsStream("/statement/statement-words.json")) {
            return JsonMapper.builder().build().readValue(in, StatementWords.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
