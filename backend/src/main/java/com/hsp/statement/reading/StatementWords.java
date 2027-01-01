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
 * @param noPayerName words that are never the name of a payer
 * @param beforeLabel words after which {@code B 302} is a flat and not the initial of a payer with a number behind it
 * @param shortForms {@code A/C 101} is an account, not flat C-101
 */
public record StatementWords(Map<Field, List<String>> headings, List<String> credit, List<String> debit, List<String> accountNumber, List<String> total, List<String> cheque,
        List<String> cash, List<String> upi, List<String> noPayerName, List<String> beforeLabel, List<String> shortForms) {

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
